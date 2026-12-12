<div align="center">

# WhatsAppChecker | EduPulse Intelligence

**AI-powered conversational intelligence and organizational escalation analysis**

[![Python](https://img.shields.io/badge/Python-3776AB?logo=python&logoColor=white)](https://www.python.org/)
[![FastAPI](https://img.shields.io/badge/FastAPI-009688?logo=fastapi&logoColor=white)](https://fastapi.tiangolo.com/)
[![Streamlit](https://img.shields.io/badge/Streamlit-FF4B4B?logo=streamlit&logoColor=white)](https://streamlit.io/)
[![PyTorch](https://img.shields.io/badge/PyTorch-EE4C2C?logo=pytorch&logoColor=white)](https://pytorch.org/)
[![Transformers](https://img.shields.io/badge/Hugging%20Face-Transformers-FFD21E)](https://huggingface.co/docs/transformers/)
[![BERTopic](https://img.shields.io/badge/Topic%20Modeling-BERTopic-6957C5)](https://maartengr.github.io/BERTopic/)

*Turning unstructured conversations into actionable organizational intelligence.*

[Overview](#overview) · [Architecture](#system-architecture) · [Mathematics](#mathematical-formulation) · [Quickstart](#getting-started) · [API](#api-reference) · [Roadmap](#roadmap)

</div>

## Overview

WhatsAppChecker, presented in the application as EduPulse Intelligence, is a modular natural language processing system designed to identify potentially escalating organizational issues in text conversations. It combines pretrained transformer classifiers, toxicity detection, semantic topic discovery and deterministic business rules to produce interpretable message-level risk scores and conversation-level summaries.

Unlike polarity-only sentiment analysis, the system distinguishes emotional tone from operational intent. A politely worded unresolved support request can therefore receive a high risk score even when it contains no overtly hostile language.

The project provides a FastAPI interface for single-message inference and a Streamlit interface designed for analyzing exported WhatsApp conversations. It is an early-stage decision-support prototype, not a validated predictor of future incidents or a live WhatsApp integration.

## Problem statement

Organizations often coordinate support, operations and stakeholder communications through messaging groups. Reviewing long conversations manually is time-consuming; conventional sentiment classifiers may miss neutral but urgent operational problems. WhatsAppChecker addresses this by combining semantic intent, emotion, harmful-language signals and organization-specific patterns with an explicit prioritization mechanism.

## Capabilities

| Capability | Implementation |
|---|---|
| Chat ingestion | Text exports from supported Android and iOS formats; multiline reconstruction |
| Text preparation | Unicode cleanup, lowercase normalization, URL and punctuation removal, noise filtering |
| Emotion recognition | Pretrained DistilRoBERTa classifier |
| Intent recognition | Zero-shot natural language inference over 18 candidate categories |
| Toxicity analysis | Detoxify scores for toxicity, severe toxicity, insult and threat (API path) |
| Language identification | `langdetect` on cleaned text (API path) |
| Explainable severity | Explicit weights, phrase matches, critical overrides and bounded scores |
| Triage | Green, yellow and red priorities |
| Topic discovery | BGE embeddings with BERTopic |
| Group analytics | Average severity and emotion/intent counts |
| Integration | Bearer-token protected analysis endpoint and interactive API documentation |

> **Implementation status:** The API and dashboard are present in source, but the dashboard currently uses an outdated severity-function signature. The dependency manifest also omits Detoxify. See [Known limitations](#known-limitations-and-implementation-status) before running. No end-to-end runtime verification or benchmark is claimed here.

## Use cases

| Domain | Example | Intended benefit |
|---|---|---|
| Educational institutions | Repeated student support concerns | Prioritize unresolved administrative issues |
| Customer support | Delays, refund requests, dissatisfaction | Triage messages for manual investigation |
| Internal operations | Unclear decisions or coordination problems | Surface recurring operational friction |
| Community management | Hostile interactions or threats | Assist authorized moderators with review |
| Service quality | Repeated complaints across exported conversations | Discover recurring themes for improvement |

Scores should support human review rather than serve as proof of misconduct or the sole basis for consequential decisions.

## System architecture

### High-level logical architecture

```mermaid
flowchart TD
    A[WhatsApp TXT export] --> B[Streamlit dashboard]
    C[External API client] --> D[FastAPI]
    D --> E[Bearer authentication and request validation]
    B --> F[Chat parser]
    F --> G[Text cleaning and noise filtering]
    E --> H[Text cleaning]
    H --> L[Language detection]
    G --> M[Emotion classifier]
    G --> N[Zero-shot intent classifier]
    H --> M
    H --> N
    H --> O[Detoxify toxicity classifier]
    M --> P[Weighted severity engine]
    N --> P
    O --> P
    Q[Keyword patterns and critical overrides] --> P
    P --> R[Traffic-light classification]
    G --> S[BGE embeddings and BERTopic]
    R --> T[Group aggregation]
    T --> U[Dashboard output]
    S -. computed but not rendered in current UI .-> U
    R --> V[Structured JSON response]
    L --> V
```

The diagram represents the intended shared-service architecture. The API already supplies all four arguments to the severity engine; the dashboard's equivalent integration needs repair. Topic modeling is a separate analytical branch and does not directly contribute to message severity.

### Processing sequence

```mermaid
sequenceDiagram
    participant C as API client
    participant A as FastAPI
    participant N as NLP services
    participant S as Severity engine
    participant T as Traffic classifier
    C->>A: POST /analyze-message + Bearer token
    A->>A: Authenticate and validate
    A->>A: Clean message
    A->>N: Detect language, emotion, intent, toxicity
    N-->>A: Labels, confidence and toxicity scores
    A->>S: Message and model outputs
    S-->>A: Severity score and matched signals
    A->>T: Score and signals
    T-->>A: Priority classification
    A-->>C: Structured JSON
```

## NLP pipeline

### 1. Conversation ingestion

The parser reconstructs records containing `date`, `time`, `sender` and `message` using regular expressions for slash-separated Android and iOS export formats. Subsequent lines without a recognized header are appended to the preceding record. Dates and times are captured as text; they are not used for temporal inference.

### 2. Preprocessing

The cleaning stage lowercases text, removes URLs and characters outside its ASCII-oriented allowlist, and collapses whitespace. The dashboard additionally excludes media placeholders, system notifications and very short messages. The API does not invoke that noise filter.

### 3. Model registry

| Task | Model | Method |
|---|---|---|
| Emotion | [`j-hartmann/emotion-english-distilroberta-base`](https://huggingface.co/j-hartmann/emotion-english-distilroberta-base) | Supervised transformer classification |
| Intent | [`MoritzLaurer/mDeBERTa-v3-base-mnli-xnli`](https://huggingface.co/MoritzLaurer/mDeBERTa-v3-base-mnli-xnli) | Zero-shot NLI classification |
| Toxicity | [Detoxify original](https://github.com/unitaryai/detoxify) | Multi-label harmful-language classification |
| Embeddings | [`BAAI/bge-small-en-v1.5`](https://huggingface.co/BAAI/bge-small-en-v1.5) | Dense semantic representation |
| Topics | [BERTopic](https://maartengr.github.io/BERTopic/) | Default UMAP, HDBSCAN and c-TF-IDF pipeline |

The application performs inference with existing model checkpoints rather than training the classifiers from scratch. Emotion inference uses batches of 32 in the dashboard; the intent batch helper currently iterates over messages sequentially.

## Mathematical formulation

The following equations distinguish model-level mathematical background from the repository-specific decision rules. The transformer and BERTopic internals are provided by their respective libraries.

### Transformer representation

For token representations projected to queries $Q$, keys $K$ and values $V$, scaled dot-product attention is conventionally expressed as:

$$
\operatorname{Attention}(Q,K,V)=\operatorname{softmax}\left(\frac{QK^\top}{\sqrt{d_k}}\right)V
$$

Here $d_k$ is the key dimension. Contextual representations help classifiers distinguish text meaning rather than relying solely on keyword frequency.

### Emotion classification

For a message $x$, the pretrained emotion model produces logits $z_e(x)$ over emotion classes $e$:

$$
p(e\mid x)=\frac{\exp(z_e(x))}{\sum_j\exp(z_j(x))},\qquad \hat e=\arg\max_e p(e\mid x)
$$

The application returns the top label and its confidence rounded to three decimal places. The standard model labels are anger, disgust, fear, joy, neutral, sadness and surprise. The severity engine consumes the label, not its confidence.

### Zero-shot intent classification

Each candidate intent $c_j$ is converted into a textual hypothesis by the Transformers pipeline. The message is the premise. Let $a_j$ denote the entailment logit from the NLI model. With `multi_label=False`, the pipeline normalizes entailment logits across candidate labels:

$$
p(c_j\mid x,\mathcal C)=\frac{\exp(a_j)}{\sum_{k=1}^{18}\exp(a_k)},\qquad \hat c=\arg\max_j p(c_j\mid x,\mathcal C)
$$

This confidence is relative to the candidate set, not a calibrated probability of an incident. Zero-shot classification allows the candidate taxonomy to change without retraining the model.

### Toxicity analysis

A multi-label classifier independently estimates toxicity-related scores. For class logit $u_k$, the standard sigmoid formulation is:

$$
t_k=\sigma(u_k)=\frac{1}{1+\exp(-u_k)}
$$

The service retains four values: general toxicity $t$, insult $i$, threat $h$ and severe toxicity $v$, each rounded to three decimal places.

### Hybrid escalation severity engine

This is the application-specific decision layer. Let $w_e$ and $w_c$ be fixed lookup weights for the predicted emotion and intent, respectively. Let $\mathcal P$ be the configured escalation phrase set and $\mathcal K$ the critical phrase set.

$$
H(x)=\sum_{p\in\mathcal P}\mathbf{1}[p\text{ occurs in }x]
$$

Each configured phrase is counted at most once using substring matching; repeated occurrences of the same phrase do not increase its contribution.

$$
R(x)=w_e(\hat e)+w_c(\hat c)+50t+40i+80h+80v+20H(x)
$$

The critical phrase override is applied before the length adjustment:

$$
R^*(x)=\begin{cases}\max(R(x),90)&\exists k\in\mathcal K:k\text{ occurs in }x\\R(x)&\text{otherwise}\end{cases}
$$

For the current implementation, with $n_w$ whitespace-separated words:

$$
L(x)=10\mathbf{1}[n_w>80]
$$

The source contains a subsequent `elif` for more than 150 words, but that branch is unreachable because the earlier condition already includes those inputs.

The final score is clipped after rounding:

$$
S(x)=\min(100,\max(0,\operatorname{round}(R^*(x)+L(x))))
$$

The score is a bounded heuristic index, not a probability. Its coefficients are manually specified, not learned or empirically calibrated in the repository.

<details>
<summary><b>Emotion and intent weight configuration</b></summary>

| Emotion | Weight |
|---|---:|
| Anger | 30 |
| Fear | 20 |
| Sadness | 15 |
| Disappointment | 25 |
| Surprise | 5 |
| Neutral | 0 |
| Joy | -20 |

Unmapped labels default to zero. In particular, disgust is not explicitly weighted, while disappointment is not a standard output of the selected emotion model.

| Intent | Weight |
|---|---:|
| General update, document submission, neutral discussion | 0 |
| Information sharing | 5 |
| Positive feedback | -20 |
| Clarification request | 15 |
| Support delay, service dissatisfaction | 70 |
| Urgent request | 40 |
| Accountability issue | 80 |
| Team coordination issue | 60 |
| Operational confusion | 50 |
| Hostile complaint, management criticism | 85 |
| Reputational attack, legal escalation | 100 |
| Trust breakdown | 95 |
| Escalation | 90 |

See [`message_severity_service.py`](services/message_severity_service.py) for the complete pattern configuration and default behavior.

</details>

The matched-signal list records positive-weight labels, phrase matches and overrides. Toxicity, insult and threat are explicitly recorded when their scores exceed 0.35, 0.25 and 0.15 respectively. These explanations describe which rules contributed; they are not token-level neural attribution.

### Worked example (illustrative, not measured inference)

Suppose a short message receives emotion `anger`, intent `support delay`, toxicity 0.10, insult 0.05, threat 0 and severe toxicity 0, and matches one noncritical escalation phrase.

$$
R=30+70+50(0.10)+40(0.05)+20=127
$$

$$
S=\min(100,127)=100
$$

The message is classified as Critical and RED. The example also illustrates saturation: distinct high-risk messages can share the maximum score.

### Severity labels and traffic-light classification

| Score interval | Severity label | Default traffic light |
|---|---|---|
| 0–29 | Low | Green |
| 30–59 | Moderate | Yellow |
| 60–79 | High | Red |
| 80–100 | Critical | Red |

The traffic-light service also forces RED when any configured critical signal is present, including hostile complaints, legal escalation, reputational attacks, trust breakdown or the critical-escalation marker.

$$
T(x)=\begin{cases}\text{RED}&\text{critical signal present or }S(x)\ge60\\\text{YELLOW}&30\le S(x)<60\text{ and no critical signal}\\\text{GREEN}&\text{otherwise}\end{cases}
$$

### Group severity aggregation

For $N$ analyzed messages:

$$
G=\operatorname{round}\left(\frac{1}{N}\sum_{j=1}^{N}S(x_j),2\right)
$$

The empty-input case returns zero with a Healthy label. Group risk is Healthy for $G<30$, Monitor for $30\le G<60$, and Critical for $G\ge60$.

An average can hide isolated critical messages. A low group average must not replace message-level review.

Emotion and intent distributions are computed by counting labels:

$$
D_c=\sum_{j=1}^{N}\mathbf{1}[\hat c_j=c]
$$

### Semantic topic discovery

BERTopic discovers conversation themes independently of the escalation score:

```mermaid
flowchart LR
    A[Eligible messages] --> B[BGE embeddings]
    B --> C[UMAP reduction]
    C --> D[HDBSCAN clustering]
    D --> E[Class-based TF-IDF]
    E --> F[Topic words and representative messages]
```

The BGE encoder maps text to a dense 384-dimensional embedding. A standard semantic similarity measure for embedding vectors is cosine similarity:

$$
\operatorname{cos}(a,b)=\frac{a^\top b}{\|a\|_2\|b\|_2}
$$

This is explanatory background, not a separate similarity-search function in the application. BERTopic uses its library defaults for dimensionality reduction and density-based clustering.

For the default class-based TF-IDF representation, let $f_{w,c}$ be the frequency of word $w$ in the aggregated documents of topic $c$, $A$ the average number of words per class and $f_w$ the word frequency across classes:

$$
\operatorname{cTFIDF}(w,c)=\frac{f_{w,c}}{\sum_v f_{v,c}}\log\left(1+\frac{A}{f_w}\right)
$$

This weights terms that characterize a topic relative to other topics. The service excludes the outlier label `-1`, returns up to ten representative words and three representative documents per topic, and skips fitting when fewer than five messages remain. The dashboard passes at most the first 300 eligible messages longer than six words. Small or homogeneous inputs may produce no topics.

## Technology stack

| Layer | Technologies |
|---|---|
| Language | Python |
| Deep learning | PyTorch, Hugging Face Transformers |
| Semantic embeddings | Sentence Transformers, BGE |
| Content moderation | Detoxify (additional installation currently required) |
| Unsupervised NLP | BERTopic, UMAP, HDBSCAN, scikit-learn |
| Data manipulation | Pandas, NumPy |
| Web API | FastAPI, Pydantic, Uvicorn |
| User interface | Streamlit; Plotly imported for visualization |
| Configuration | python-dotenv, environment variables |
| Language identification | langdetect |
| Parsing | Python regular expressions |

## Repository structure

Key files verified from the application and service imports (not an exhaustive filesystem listing):

```text
WhatsAppChecker/
├── api/
│   ├── main.py                       # FastAPI initialization
│   ├── security.py                   # Bearer-token validation
│   └── routes/
│       ├── analyze_message.py        # Single-message inference
│       └── health.py                 # Health endpoint
├── parser/
│   └── whatsapp_parser.py            # Chat export parsing
├── services/
│   ├── preprocessing_service.py     # Text normalization
│   ├── noise_filter_service.py       # Non-content filtering
│   ├── language_service.py           # Language identification
│   ├── emotion_service.py            # Emotion inference
│   ├── intent_service.py             # Zero-shot intent inference
│   ├── toxicity_service.py           # Toxicity inference
│   ├── message_severity_service.py   # Weighted risk scoring
│   ├── severity_service.py           # Group risk aggregation
│   ├── traffic_light_service.py      # Priority rules
│   ├── topic_service.py              # Semantic topic discovery
│   └── analytics_service.py          # Distribution summaries
├── app.py                            # Streamlit application
├── requirements.txt                  # Dependencies
├── .gitignore
└── README.md
```

## Getting started

### Prerequisites

- Python in an environment compatible with PyTorch, Transformers and BERTopic; Python 3.10 or 3.11 is a reasonable starting point, not a tested compatibility guarantee.
- Internet access for initial model downloads.
- Sufficient RAM and disk space for multiple pretrained checkpoints. GPU is not explicitly required by the code; CPU inference may be slow.

### 1. Clone and create a virtual environment

```bash
git clone https://github.com/Vaibhav0056/WhatsAppChecker.git
cd WhatsAppChecker
python -m venv .venv
```

**Windows PowerShell**

```powershell
.\.venv\Scripts\Activate.ps1
```

**Linux / macOS**

```bash
source .venv/bin/activate
```

### 2. Install dependencies

```bash
python -m pip install --upgrade pip
pip install -r requirements.txt
pip install detoxify
```

The final command compensates for the missing dependency in the currently inspected manifest. Dependency versions are unpinned; reproducible deployments require a tested lockfile.

### 3. Configure authentication

Create a `.env` file in the project root:

```dotenv
API_KEY=replace_with_a_long_random_secret
```

Do not commit the secret. Generate a random value locally if needed:

```bash
python -c "import secrets; print(secrets.token_urlsafe(32))"
```

### 4. Start the API

```bash
uvicorn api.main:app --host 127.0.0.1 --port 8000
```

- Interactive Swagger documentation: http://127.0.0.1:8000/docs
- ReDoc: http://127.0.0.1:8000/redoc
- Health endpoint: http://127.0.0.1:8000/health

Models are initialized by their service modules and may download on first startup.

### 5. Start the dashboard

Apply the two dashboard fixes described in Known limitations first. Then run:

```bash
streamlit run app.py
```

Open http://localhost:8501. Export an authorized WhatsApp conversation without media, select its `.txt` file, and review the group score and color-coded message table.

Example synthetic export:

```text
12/12/26, 10:00 AM - Alex: The report has been submitted.
12/12/26, 10:05 AM - Sam: Could you clarify the next step?
12/12/26, 10:30 AM - Alex: I am still waiting for a response.
```

The project does not connect to WhatsApp accounts or automatically retrieve messages.

## API reference

| Method | Endpoint | Authentication | Purpose |
|---|---|---|---|
| GET | `/health` | None | Basic process health |
| POST | `/analyze-message` | Bearer token | Analyze one text message |
| GET | `/docs` | None by default | Interactive OpenAPI documentation |

### Analyze a message

```bash
curl -X POST http://127.0.0.1:8000/analyze-message \
  -H "Authorization: Bearer YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"message":"I am still waiting for a response."}'
```

Python client example (standard library only):

```python
import json
import os
from urllib.request import Request, urlopen

request = Request(
    "http://127.0.0.1:8000/analyze-message",
    data=json.dumps({"message": "Could you clarify the deadline?"}).encode(),
    headers={
        "Content-Type": "application/json",
        "Authorization": f"Bearer {os.environ['API_KEY']}",
    },
    method="POST",
)
with urlopen(request, timeout=120) as response:
    print(json.load(response))
```

Set `API_KEY` in the client process environment before running the example; the client does not load `.env` automatically.

Illustrative response shape (synthetic values, not a recorded model prediction):

```json
{
  "message": "I am still waiting for a response.",
  "language": "en",
  "emotion": "neutral",
  "emotion_score": 0.8,
  "primary_category": "support delay",
  "intent_confidence": 0.75,
  "toxicity": 0.0,
  "severe_toxicity": 0.0,
  "insult": 0.0,
  "threat": 0.0,
  "message_severity": 90,
  "severity_label": "Critical",
  "matched_signals": ["support delay", "still waiting"],
  "traffic_light": "RED",
  "priority": "Immediate Attention Required"
}
```

The score in this example follows the configured rule: 70 intent points plus 20 phrase-match points. Signal ordering may vary because the implementation deduplicates them using a set.

### Response fields

| Field | Meaning |
|---|---|
| `message`, `language` | Original input and detected language |
| `emotion`, `emotion_score` | Top emotion label and confidence |
| `primary_category`, `intent_confidence` | Top zero-shot category and confidence |
| `toxicity`, `severe_toxicity`, `insult`, `threat` | Model scores between zero and one |
| `message_severity` | Bounded integer risk index |
| `severity_label` | Four-level severity designation |
| `matched_signals` | Rule-level explanations |
| `traffic_light`, `priority` | Three-level triage result and action description |

Incorrect bearer keys produce HTTP 401. Missing credentials are handled by FastAPI's HTTPBearer dependency. Invalid request bodies are handled by Pydantic/FastAPI validation. The current analysis route catches internal exceptions and returns an `error` field rather than explicitly assigning a non-success HTTP status.

## Computational considerations

For $N$ messages, $K=18$ intent labels, average token length $L$ and $P$ configured phrases, zero-shot inference evaluates approximately $NK$ premise–hypothesis pairs. Standard dense attention has quadratic dependence on sequence length, ignoring model width and layer count. A simplified dominant attention term is $O(NKL^2)$ for the intent branch; this is not a measured runtime bound for the full application.

Phrase matching adds approximately $O(NPL)$ scanning work under a simplified linear substring-search assumption. Group aggregation is linear in $N$. Topic clustering cost depends on data size and library behavior and is not assigned a universal complexity here.

The current implementation batches emotion inference, but does not batch the intent classifier across multiple messages in a single call. The topic branch limits its input to reduce work. No latency, throughput or hardware benchmark has been published in the inspected files.

## Evaluation strategy

A rigorous evaluation should use consented, anonymized and human-annotated conversations with conversation-level train/validation/test separation if weights are tuned. The following are proposed evaluation criteria, not achieved results:

| Module | Recommended metrics |
|---|---|
| Emotion and intent | Macro-F1, per-class recall, confusion matrix |
| Toxicity | AUROC, AUPRC, subgroup error analysis |
| Escalation triage | Critical-message recall, precision, false-alarm rate |
| Severity calibration | Agreement with human ordinal ratings; rank correlation |
| Topic modeling | Topic coherence, diversity, human interpretability |
| System performance | p50/p95 latency, throughput and peak memory |

For example, critical-risk detection can be evaluated using:

$$
\mathrm{Precision}=\frac{TP}{TP+FP},\qquad \mathrm{Recall}=\frac{TP}{TP+FN},\qquad F_1=\frac{2PR}{P+R}
$$

Compare emotion-only, intent-only, model-only and hybrid scoring baselines to determine whether each signal improves prioritization. Validate thresholds on held-out data rather than assuming the current weights are optimal.

## Security, privacy and responsible use

- Analyze only conversations you are authorized to access, with appropriate consent and data-handling controls.
- The API uses a shared bearer secret; this is not a complete identity management or role-based authorization system. The dashboard is not authenticated by this API mechanism.
- Model inference is performed in the application process using downloaded checkpoints. This is not a guarantee of secure hosting or zero data exposure.
- The dashboard writes an uploaded file to a temporary path with `delete=False` and does not explicitly remove it. Add cleanup and retention controls before using sensitive data.
- Avoid storing raw chat content or secrets in logs. Use HTTPS, rate limiting, request-size limits and access controls before exposing the API publicly.
- Treat predictions as uncertain triage signals. Do not use them for covert surveillance, automated punitive decisions or determining an individual's character or mental state.

## Known limitations and implementation status

The following issues were identified through static source review. They are not presented as already fixed.

| Finding | Recommended correction |
|---|---|
| Dashboard calls the severity function with three arguments and label strings; the function expects four arguments and result dictionaries | Pass full emotion and intent dictionaries plus a toxicity dictionary; add Detoxify inference to the dashboard |
| Dashboard references `results_df` outside the upload-processing block | Move the results rendering inside the successful-upload block, or guard it with explicit state |
| Detoxify is imported but absent from `requirements.txt` | Add and test a compatible Detoxify dependency |
| Greater-than-150-word scoring branch is unreachable | Check the larger threshold first if the intended policy is to add 20 points |
| Topic results and distribution summaries are computed but not rendered by the inspected dashboard | Add dedicated topic and distribution panels |
| Language detection happens after ASCII-oriented cleaning; several models are English-focused | Preserve Unicode, detect language on original input and validate multilingual pipelines |
| Noise detection is heuristic and preprocessing can remove meaningful punctuation, emoji or system-message delimiters | Refine normalization and test parser/filter behavior |
| Intent batch fallback can append defaults after partial success | Preserve exactly one ordered prediction per input |
| Confidence values are not used in severity weighting | Evaluate confidence-aware scoring and explicit uncertainty flags |
| Keyword rules do not understand negation or quoted context | Add contextual checks and validate false positives |
| Mean severity may conceal isolated high-risk messages | Report maximum severity and critical-message proportion alongside the mean |
| No temporal/thread-level reasoning | Add response-time and context-aware analysis; the current system does not measure actual SLA delays |
| Unpinned dependencies and no verified benchmark | Introduce a lockfile, automated tests and evaluation reports |

### Minimal dashboard interface correction

Import `detect_toxicity` from `services.toxicity_service`, then replace the outdated severity call in `app.py` with:

```python
toxicity_result = detect_toxicity(message)
severity = calculate_message_severity(
    message, emotion_result, intent_result, toxicity_result
)
```

Also indent the final message-table rendering block so it executes only after `results_df` is constructed. This is a proposed source correction, not a tested patch.

## Roadmap

- [ ] Resolve dashboard/API service-interface drift and dependency issues.
- [ ] Add unit tests for parsing, scoring boundaries, overrides and authentication.
- [ ] Centralize single-message and bulk inference in a shared orchestration service.
- [ ] Add Unicode-preserving multilingual preprocessing and model evaluation.
- [ ] Implement confidence-aware risk scoring and threshold calibration.
- [ ] Add thread context, temporal trends and measured response delays.
- [ ] Render topic clusters, risk distributions and critical-message summaries.
- [ ] Add authenticated dashboard access, data retention policies and secure deployment.
- [ ] Introduce batching, caching, reproducible environments and optional containerization.

## Contributing

Fork the repository, create a feature branch, implement and test the change, and open a pull request explaining the motivation and expected behavior. Use synthetic or properly anonymized messages in examples and tests. Do not commit private chats, API keys or model artifacts.

## References and acknowledgements

- Vaswani et al., [Attention Is All You Need](https://arxiv.org/abs/1706.03762).
- Grootendorst, [BERTopic: Neural topic modeling with a class-based TF-IDF procedure](https://arxiv.org/abs/2203.05794).
- [Hugging Face Transformers](https://huggingface.co/docs/transformers/) and the model authors linked in the model registry.
- [Detoxify](https://github.com/unitaryai/detoxify), [Sentence Transformers](https://www.sbert.net/), [UMAP](https://umap-learn.readthedocs.io/) and [HDBSCAN](https://hdbscan.readthedocs.io/).

## License

No license file was visible in the inspected repository root. Add an explicit license if you intend to grant others permission to reuse or redistribute the project. Third-party models and libraries retain their respective licenses.

## Author

**Vaibhav Kashyap** — [GitHub](https://github.com/Vaibhav0056)

---

<div align="center">
Built to make organizational communication easier to understand, prioritize and improve.
</div>
