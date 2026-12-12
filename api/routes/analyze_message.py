from threading import Lock, Semaphore

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from api.security import verify_api_key
from services.message_analysis_service import analyze_text


router = APIRouter()
inference_slot = Semaphore(1)
topic_slot = Lock()
MOBILE_MODEL_CHARACTER_LIMIT = 768


class MessageRequest(BaseModel):
    message: str


class MobileMessageRequest(BaseModel):
    message: str = Field(min_length=1, max_length=16384)


class TopicsRequest(BaseModel):
    messages: list[str] = Field(min_length=5, max_length=100)


@router.get("/mobile/connection")
def mobile_connection(_: str = Depends(verify_api_key)):
    return {"connected": True}


@router.post("/analyze-message")
def analyze_message(request: MessageRequest, _: str = Depends(verify_api_key)):
    try:
        with inference_slot:
            return analyze_text(request.message)
    except Exception as error:
        return {"error": str(error)}


@router.post("/mobile/analyze-message")
def analyze_mobile_message(request: MobileMessageRequest, _: str = Depends(verify_api_key)):
    if not request.message.strip():
        raise HTTPException(422, "A message must contain text")
    if not inference_slot.acquire(blocking=False):
        raise HTTPException(503, "Message analysis is busy")
    try:
        return analyze_text(request.message, strict=True, model_character_limit=MOBILE_MODEL_CHARACTER_LIMIT)
    except Exception as error:
        raise HTTPException(503, "Message analysis unavailable") from error
    finally:
        inference_slot.release()


@router.post("/analyze-topics")
def analyze_topics(request: TopicsRequest, _: str = Depends(verify_api_key)):
    if any(len(message) > 2048 for message in request.messages):
        raise HTTPException(422, "Topic input exceeds the maximum message length")
    if not topic_slot.acquire(blocking=False):
        raise HTTPException(503, "Topic analysis is busy")
    try:
        from services.topic_service import detect_topics

        return {
            "topics": [
                {"count": topic["Count"], "terms": topic["Representation"][:5]}
                for topic in detect_topics(request.messages, strict=True)
            ]
        }
    except Exception as error:
        raise HTTPException(503, "Topic analysis unavailable") from error
    finally:
        topic_slot.release()
