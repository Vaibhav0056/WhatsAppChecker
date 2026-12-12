"""Measure the single-message analysis path against labeled JSONL messages."""

import argparse
import hashlib
import json
from collections import Counter
from importlib.metadata import version
from pathlib import Path
from statistics import median, quantiles
from time import perf_counter

from sklearn.metrics import classification_report, confusion_matrix


RISK_LABELS = ["GREEN", "YELLOW", "RED"]
TOXICITY_THRESHOLD = 0.35


def classification_metrics(expected, predicted, labels):
    return {
        "label_order": labels,
        "classification_report": classification_report(
            expected, predicted, labels=labels, output_dict=True, zero_division=0
        ),
        "confusion_matrix": confusion_matrix(
            expected, predicted, labels=labels
        ).tolist(),
    }


def binary_metrics(expected, predicted):
    tn, fp, fn, tp = confusion_matrix(expected, predicted, labels=[False, True]).ravel()
    return {
        "accuracy": (tp + tn) / len(expected),
        "precision": tp / (tp + fp) if tp + fp else 0.0,
        "recall": tp / (tp + fn) if tp + fn else 0.0,
        "f1": 2 * tp / (2 * tp + fp + fn) if 2 * tp + fp + fn else 0.0,
        "true_positives": int(tp),
        "false_positives": int(fp),
        "true_negatives": int(tn),
        "false_negatives": int(fn),
    }


def run_benchmark(dataset_path, intent_batch_size=1):
    import torch

    torch.set_num_threads(4)
    from api.routes.analyze_message import MessageRequest, analyze_message
    from services.intent_service import intent_classifier

    # Batch candidate-label pairs in this process while keeping the API handler intact.
    intent_classifier._batch_size = intent_batch_size

    raw_dataset = dataset_path.read_bytes()
    cases = [json.loads(line) for line in raw_dataset.decode("utf-8").splitlines() if line.strip()]
    if not cases:
        raise ValueError("Dataset must contain at least one labeled message.")
    if len({case["id"] for case in cases}) != len(cases):
        raise ValueError("Dataset contains duplicate case IDs.")

    warmup = analyze_message(MessageRequest(message="The meeting starts at ten."), _="")
    if "error" in warmup:
        raise RuntimeError(f"Warm-up failed: {warmup['error']}")

    predictions = []
    latencies_ms = []
    for index, case in enumerate(cases, start=1):
        started = perf_counter()
        response = analyze_message(MessageRequest(message=case["message"]), _="")
        latencies_ms.append((perf_counter() - started) * 1000)
        if "error" in response:
            raise RuntimeError(f"Analysis failed on {case['id']}: {response['error']}")
        predictions.append({
            "id": case["id"],
            "risk": response["traffic_light"],
            "severity": response["message_severity"],
            "intent": response["primary_category"],
            "intent_confidence": response["intent_confidence"],
            "emotion": response["emotion"],
            "emotion_score": response["emotion_score"],
            "toxicity": response["toxicity"],
            "matched_signals": sorted(response["matched_signals"]),
        })
        if index % 9 == 0 or index == len(cases):
            print(f"Scored {index}/{len(cases)} messages", flush=True)

    expected_risk = [case["risk"] for case in cases]
    predicted_risk = [prediction["risk"] for prediction in predictions]
    report = {
        "dataset": dataset_path.name,
        "dataset_sha256": hashlib.sha256(raw_dataset).hexdigest(),
        "package_versions": {
            name: version(name) for name in ("torch", "transformers", "detoxify", "scikit-learn")
        },
        "messages": len(cases),
        "intent_candidate_batch_size": intent_batch_size,
        "expected_risk_counts": dict(Counter(expected_risk)),
        "predicted_risk_counts": dict(Counter(predicted_risk)),
        "risk": classification_metrics(expected_risk, predicted_risk, RISK_LABELS),
        "review_yellow_or_red": binary_metrics(
            [label != "GREEN" for label in expected_risk],
            [label != "GREEN" for label in predicted_risk],
        ),
        "red_only": binary_metrics(
            [label == "RED" for label in expected_risk],
            [label == "RED" for label in predicted_risk],
        ),
        "toxicity_threshold": TOXICITY_THRESHOLD,
        "toxicity": binary_metrics(
            [case["toxic"] for case in cases],
            [prediction["toxicity"] > TOXICITY_THRESHOLD for prediction in predictions],
        ),
        "warm_handler_latency_ms": {
            "median": median(latencies_ms),
            "p95": quantiles(latencies_ms, n=100, method="inclusive")[94]
            if len(latencies_ms) > 1 else latencies_ms[0],
        },
        "predictions": predictions,
    }
    for field in ("intent", "emotion"):
        expected = [case[field] for case in cases]
        predicted = [prediction[field] for prediction in predictions]
        report[field] = classification_metrics(
            expected, predicted, sorted(set(expected) | set(predicted))
        )
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--dataset", type=Path, default=Path(__file__).with_name("synthetic_messages.jsonl")
    )
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument(
        "--intent-batch-size", type=int, choices=range(1, 19), default=1,
        metavar="1-18", help="Candidate labels per model forward pass.",
    )
    args = parser.parse_args()
    report = run_benchmark(args.dataset, args.intent_batch_size)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {args.output}")


if __name__ == "__main__":
    main()
