"""Measure BGE similarity and BERTopic clustering against synthetic topic labels."""

import argparse
import hashlib
import json
import random
from importlib.metadata import version
from itertools import combinations
from pathlib import Path

import numpy as np
from sklearn.metrics import adjusted_rand_score, roc_auc_score
from sklearn.metrics.pairwise import cosine_similarity


def run_benchmark(dataset_path):
    import torch

    torch.set_num_threads(4)
    from services.embedding_service import generate_embedding
    from services.preprocessing_service import clean_text
    from services.topic_service import detect_topics, topic_model

    raw_dataset = dataset_path.read_bytes()
    topics = json.loads(raw_dataset)
    cases = [
        (label, clean_text(message))
        for label, messages in topics.items()
        for message in messages
    ]
    random.Random(42).shuffle(cases)
    cases = [(label, message) for label, message in cases if len(message.split()) > 6][:300]
    expected, messages = zip(*cases)

    vectors = [generate_embedding(message) for message in messages]
    if any(not vector for vector in vectors):
        raise RuntimeError("BGE did not return an embedding for every message.")
    similarities = cosine_similarity(vectors)
    same_topic = []
    scores = []
    for i, j in combinations(range(len(messages)), 2):
        same_topic.append(expected[i] == expected[j])
        scores.append(similarities[i, j])

    np.random.seed(42)
    summaries = detect_topics(messages)
    assigned = topic_model.topics_
    if assigned is None or len(assigned) != len(messages):
        raise RuntimeError("BERTopic did not assign a cluster label to every message.")
    outliers = sum(label == -1 for label in assigned)
    return {
        "dataset": dataset_path.name,
        "dataset_sha256": hashlib.sha256(raw_dataset).hexdigest(),
        "package_versions": {
            name: version(name)
            for name in ("torch", "sentence-transformers", "bertopic", "umap-learn", "hdbscan")
        },
        "messages": len(messages),
        "reference_topics": len(set(expected)),
        "embedding_dimensions": len(vectors[0]),
        "embedding_pairs": len(scores),
        "same_topic_pairs": sum(same_topic),
        "embedding_similarity_roc_auc": roc_auc_score(same_topic, scores),
        "discovered_topics": len(set(assigned) - {-1}),
        "outliers": outliers,
        "assignment_coverage": 1 - outliers / len(messages),
        "adjusted_rand_index": adjusted_rand_score(expected, assigned),
        "summaries": summaries,
        "assignments": [
            {"message": message, "reference_topic": label, "cluster": int(cluster)}
            for message, label, cluster in zip(messages, expected, assigned)
        ],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = run_benchmark(Path(__file__).with_name("synthetic_topics.json"))
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {args.output}")


if __name__ == "__main__":
    main()
