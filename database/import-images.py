#!/usr/bin/env python3
"""Import a relative image-path manifest with psql; no image bytes enter PostgreSQL."""
import argparse
import csv
import hashlib
import io
import pathlib
import subprocess


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("dataset_directory", type=pathlib.Path)
    parser.add_argument("--database", default="fashion_store")
    args = parser.parse_args()
    image_root = args.dataset_directory / "images"
    if not image_root.is_dir():
        parser.error(f"Missing image directory: {image_root}")
    manifest = io.StringIO()
    writer = csv.writer(manifest, lineterminator="\n")
    count = 0
    for image in sorted(image_root.rglob("*")):
        if image.is_file() and image.suffix.lower() in {".jpg", ".jpeg", ".png"}:
            if len(image.stem) != 10 or not image.stem.isascii() or not image.stem.isdigit():
                parser.error(f"Unexpected article image filename: {image.name}")
            writer.writerow([image.stem, image.relative_to(args.dataset_directory).as_posix()])
            count += 1
    if not count:
        parser.error("No article images found")
    data = manifest.getvalue()
    digest = hashlib.sha256(data.encode("utf-8")).hexdigest()
    # SQL interpolation is restricted to locally computed hexadecimal/integer values.
    sql = f"""\\set ON_ERROR_STOP on
BEGIN;
SELECT pg_advisory_xact_lock(20261124, 1);
CREATE TEMP TABLE image_manifest (article_id text, image_path text) ON COMMIT DROP;
COPY image_manifest FROM STDIN WITH (FORMAT csv);
{data}\\.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM image_manifest m LEFT JOIN public.products p ON p.article_id=m.article_id WHERE p.id IS NULL) THEN
        RAISE EXCEPTION 'Image manifest contains an article absent from products';
    END IF;
    IF EXISTS (SELECT 1 FROM public.import_batches WHERE source_key='images' AND file_checksum <> '{digest}') THEN
        RAISE EXCEPTION 'Image manifest changed; use a reviewed refresh procedure';
    END IF;
END;
$$;
INSERT INTO public.product_images (product_id, image_path, display_order)
SELECT p.id, m.image_path, (row_number() OVER (PARTITION BY p.id ORDER BY m.image_path) - 1)::integer
FROM image_manifest m JOIN public.products p ON p.article_id=m.article_id
ON CONFLICT (product_id, image_path) DO NOTHING;
INSERT INTO public.import_batches (source_key, source_filename, file_checksum, row_count)
VALUES ('images', 'images-path-manifest', '{digest}', {count})
ON CONFLICT (source_key, file_checksum) DO NOTHING;
DO $$
BEGIN
    IF (SELECT count(*) FROM image_manifest m JOIN public.products p ON p.article_id=m.article_id
        JOIN public.product_images i ON i.product_id=p.id AND i.image_path=m.image_path) <> {count} THEN
        RAISE EXCEPTION 'Image reference count does not match the manifest';
    END IF;
END;
$$;
COMMIT;
ANALYZE public.product_images;
"""
    subprocess.run(
        ["psql", "-X", "-w", "-d", args.database, "-v", "ON_ERROR_STOP=1", "-f", "-"],
        input=sql, text=True, check=True,
    )
    print(f"Verified {count:,} image paths; manifest SHA-256: {digest}")


if __name__ == "__main__":
    main()
