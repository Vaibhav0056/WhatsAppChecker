# WhatsAppChecker

AI-powered organizational escalation intelligence platform for analyzing WhatsApp conversations.

The system detects:
- escalation risks
- support delays
- urgent operational issues
- accountability conflicts
- communication breakdowns

using transformer-based NLP models, escalation scoring engines, and traffic-light classification.

---

# Features

- Emotion Detection
- Intent Classification
- Escalation Severity Scoring
- Traffic Light Classification
- Topic Modeling
- FastAPI Backend
- Streamlit Dashboard

---

# Tech Stack

- Python
- FastAPI
- Streamlit
- HuggingFace Transformers
- BERTopic

---

# Project Structure

```text
WhatsAppChecker/
│
├── api/
├── parser/
├── services/
├── app.py
├── requirements.txt
└── README.md
```

---

# Setup

## Clone Repository

```bash
git clone https://github.com/Vaibhav0056/WhatsAppChecker.git
```

---

## Move Into Project

```bash
cd WhatsAppChecker
```

---

## Create Virtual Environment

```bash
python -m venv .venv
```

---

## Activate Virtual Environment

### Windows

```bash
.\.venv\Scripts\Activate.ps1
```

### Linux / Mac

```bash
source .venv/bin/activate
```

---

## Install Requirements

```bash
pip install -r requirements.txt
```

---

# Environment Variables

Create a `.env` file:

```env
API_KEY=your_secret_api_key
```

Example:

```env
API_KEY=edupulse_secret_key
```

---

# Run FastAPI Backend

```bash
uvicorn api.main:app --reload
```

API runs at:

```text
http://127.0.0.1:8000
```

---

# Swagger Documentation

Open:

```text
http://127.0.0.1:8000/docs
```

---

# API Authentication

Use Bearer Token Authentication.

Example:

```text
Authorization: Bearer edupulse_secret_key
```

---

# API Endpoint

## Analyze Message

```http
POST /analyze-message
```

---

## Request Body

```json
{
   "message": "Why nobody replied yet?"
}
```

---

## Example Response

```json
{
   "emotion": "anger",

   "primary_category": "support delay",

   "message_severity": 72,

   "traffic_light": "RED"
}
```

---

# Run Streamlit Dashboard

```bash
streamlit run app.py
```

Dashboard runs at:

```text
http://localhost:8501
```

---

# Notes

- Models download automatically on first run.
- Models are cached locally afterward.

---


GitHub:
https://github.com/Vaibhav0056
