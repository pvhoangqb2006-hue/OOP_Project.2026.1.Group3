"""Versioned model artifacts shared by Kaggle and the HTTP service."""

import hashlib
import io
import json
import os
import tempfile
import zipfile
from dataclasses import dataclass
from pathlib import Path

import numpy as np
from scipy import sparse

from .content import Vocabulary

FORMAT_VERSION = 2
FILES = ("features.npz", "content.npz", "collaborative.npz", "sequential.npz")


@dataclass
class Models:
    article_ids: np.ndarray
    popularity_recent: np.ndarray
    popularity_historical: np.ndarray
    vocabulary: Vocabulary
    content: sparse.csr_matrix
    collaborative: sparse.csr_matrix
    sequential: sparse.csr_matrix


@dataclass
class Release:
    models: Models
    manifest: dict
    version: str


def sha256_file(path: Path) -> str:
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def write_release(output: Path, models: Models, metadata: dict) -> None:
    """Publish only a completed, validated archive and preserve prior releases."""
    output.parent.mkdir(parents=True, exist_ok=True)
    if output.exists():
        raise FileExistsError(f"Choose a new release path: {output}")
    with tempfile.TemporaryDirectory(prefix=".recsys-", dir=output.parent) as staging:
        root = Path(staging)
        np.savez_compressed(
            root / FILES[0], article_ids=models.article_ids,
            popularity_recent=models.popularity_recent,
            popularity_historical=models.popularity_historical,
            categories=models.vocabulary.categories, terms=models.vocabulary.terms,
            idf=models.vocabulary.idf,
        )
        for name, values in zip(FILES[1:], (models.content, models.collaborative, models.sequential)):
            sparse.save_npz(root / name, values, compressed=True)
        manifest = {
            **metadata,
            "format_version": FORMAT_VERSION,
            "article_count": len(models.article_ids),
            "files": {name: sha256_file(root / name) for name in FILES},
        }
        manifest_file = root / "manifest.json"
        manifest_file.write_text(
            json.dumps(manifest, ensure_ascii=False, allow_nan=False, indent=2) + "\n",
            encoding="utf-8",
        )
        archive = root / "release.zip"
        # NPZ members are already compressed.
        with zipfile.ZipFile(archive, "w") as bundle:
            bundle.write(manifest_file, manifest_file.name)
            for name in FILES:
                bundle.write(root / name, name)
        load_release(archive)
        os.link(archive, output)


def load_release(path: Path) -> Release:
    with zipfile.ZipFile(path) as bundle:
        expected = {*FILES, "manifest.json"}
        if len(bundle.namelist()) != len(expected) or set(bundle.namelist()) != expected:
            raise ValueError("Unexpected members in model release")
        manifest_data = bundle.read("manifest.json")
        manifest = json.loads(manifest_data)
        if manifest.get("format_version") != FORMAT_VERSION:
            raise ValueError("Unsupported model release format")
        if not isinstance(manifest.get("release"), str):
            raise ValueError("Missing release name")
        sequence_gap = manifest.get("training", {}).get("sequence_max_gap_days")
        basket_cap = manifest.get("training", {}).get("basket_cap")
        if type(sequence_gap) is not int or sequence_gap < 1 or type(basket_cap) is not int or basket_cap < 1:
            raise ValueError("Missing or invalid sequential policy")
        cf_weight = manifest.get("policy", {}).get("cf_weight")
        if type(cf_weight) not in (int, float) or not 0 <= cf_weight <= 0.25:
            raise ValueError("Invalid collaborative weight")

        def checked(name: str) -> io.BytesIO:
            data = bundle.read(name)
            if hashlib.sha256(data).hexdigest() != manifest.get("files", {}).get(name):
                raise ValueError(f"Checksum mismatch for {name}")
            return io.BytesIO(data)

        with np.load(checked(FILES[0]), allow_pickle=False) as features:
            article_ids = features["article_ids"]
            recent = features["popularity_recent"]
            historical = features["popularity_historical"]
            vocabulary = Vocabulary(features["categories"], features["terms"], features["idf"])
        content, collaborative, sequential = (
            sparse.load_npz(checked(name)).tocsr() for name in FILES[1:]
        )

    count = len(article_ids)
    if (
        count < 1 or count != manifest.get("article_count")
        or article_ids.ndim != 1 or article_ids.dtype.kind != "U"
        or not np.all(article_ids[:-1] < article_ids[1:]) or not np.all(np.char.str_len(article_ids) == 10)
    ):
        raise ValueError("Unexpected article mapping")
    if (
        recent.shape != (count,) or historical.shape != (count,)
        or recent.dtype.kind not in "iu" or historical.dtype.kind not in "iu"
        or np.any(recent > historical)
        or content.shape != (count, vocabulary.dimensions)
        or collaborative.shape != (count, count) or sequential.shape != (count, count)
    ):
        raise ValueError("Model shapes do not match article mapping")
    for names in (vocabulary.categories, vocabulary.terms):
        if names.ndim != 1 or names.dtype.kind != "U" or len(set(names.tolist())) != len(names):
            raise ValueError("Invalid content vocabulary")
    if (
        vocabulary.idf.shape != vocabulary.terms.shape
        or vocabulary.idf.dtype.kind != "f"
        or np.any(vocabulary.idf <= 0)
    ):
        raise ValueError("Invalid content feature weights")
    for matrix in (content, collaborative, sequential):
        matrix.check_format(full_check=True)
        matrix.sort_indices()
    for values in (recent, historical, vocabulary.idf, content.data, collaborative.data, sequential.data):
        if not np.all(np.isfinite(values)) or np.any(values < 0):
            raise ValueError("Model scores must be finite and non-negative")

    models = Models(article_ids, recent, historical, vocabulary, content, collaborative, sequential)
    digest = hashlib.sha256(manifest_data).hexdigest()[:12]
    return Release(models, manifest, f"1.2.0+{digest}")
