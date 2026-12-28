"""Keep catalog and newly supplied product metadata in the same sparse feature space."""

import re
from dataclasses import dataclass
from math import sqrt

import numpy as np
from scipy import sparse
from sklearn.feature_extraction import DictVectorizer
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.preprocessing import normalize

TOKEN_PATTERN = r"(?u)\b\w+\b"
CATEGORY_SHARE = 0.65
TEXT_OPTIONS = {
    "dtype": np.float32, "strip_accents": "unicode", "sublinear_tf": True,
    "ngram_range": (1, 2), "token_pattern": TOKEN_PATTERN,
}


@dataclass(frozen=True)
class ContentInput:
    text: str
    tags: dict[str, float]


def category_tag(value: str) -> str:
    return "category=" + " ".join(value.casefold().split())


def input_from_product(product) -> ContentInput:
    tags = {}
    if product.category.strip():
        tags[category_tag(product.category)] = 2.0
    if product.product_type_no.strip():
        tags[f"product_type_no={product.product_type_no.strip()}"] = 2.0
    return ContentInput(f"{product.name} {product.description}", tags)


@dataclass(frozen=True)
class Vocabulary:
    categories: np.ndarray
    terms: np.ndarray
    idf: np.ndarray

    @property
    def dimensions(self) -> int:
        return len(self.categories) + len(self.terms)


class ContentEncoder:
    def __init__(self, vocabulary: Vocabulary):
        self.vocabulary = vocabulary
        self.categories = None
        self.text = None
        if len(vocabulary.categories):
            self.categories = DictVectorizer(dtype=np.float32)
            self.categories.feature_names_ = vocabulary.categories.tolist()
            self.categories.vocabulary_ = {
                name: i for i, name in enumerate(self.categories.feature_names_)
            }
        if len(vocabulary.terms):
            terms = {term: i for i, term in enumerate(vocabulary.terms.tolist())}
            self.text = TfidfVectorizer(vocabulary=terms, **TEXT_OPTIONS)
            self.text.idf_ = vocabulary.idf.astype(np.float32)

    def transform(self, inputs: list[ContentInput]) -> sparse.csr_matrix:
        if not inputs or not self.vocabulary.dimensions:
            return sparse.csr_matrix((len(inputs), self.vocabulary.dimensions), dtype=np.float32)
        blocks = []
        if self.categories is not None:
            tags = self.categories.transform([item.tags for item in inputs])
            if tags.nnz:
                tags = normalize(tags)
            blocks.append(sqrt(CATEGORY_SHARE) * tags)
        if self.text is not None:
            text = self.text.transform([item.text for item in inputs])
            blocks.append(sqrt(1 - CATEGORY_SHARE) * text)
        matrix = sparse.hstack(blocks, format="csr", dtype=np.float32)
        # A document with a missing block keeps unit norm in its available dimensions.
        return normalize(matrix).tocsr()


def fit_vocabulary(inputs: list[ContentInput]) -> Vocabulary:
    categories = DictVectorizer(dtype=np.float32).fit([item.tags for item in inputs])
    terms = np.array([], dtype="U1")
    idf = np.array([], dtype=np.float32)
    texts = [item.text for item in inputs]
    if any(re.search(TOKEN_PATTERN, item) for item in texts):
        text_encoder = TfidfVectorizer(max_features=60_000, **TEXT_OPTIONS).fit(texts)
        terms = np.asarray(text_encoder.get_feature_names_out(), dtype=str)
        idf = text_encoder.idf_.astype(np.float32)
    return Vocabulary(np.asarray(categories.get_feature_names_out(), dtype=str), terms, idf)
