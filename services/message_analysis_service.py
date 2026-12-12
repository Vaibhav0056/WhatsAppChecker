from services.language_service import detect_language
from services.message_severity_service import calculate_message_severity
from services.preprocessing_service import clean_text
from services.traffic_light_service import classify_traffic_light


def analyze_text(original_message, *, strict=False, model_character_limit=None):
    # Load the model modules only when inference is requested.
    from services.emotion_service import detect_emotion
    from services.intent_service import detect_intent
    from services.toxicity_service import detect_toxicity

    message = clean_text(original_message)
    language = detect_language(message)
    model_excerpt = model_character_limit is not None and len(message) > model_character_limit
    model_message = message
    if model_excerpt:
        tail_length = model_character_limit // 3
        model_message = f"{message[:model_character_limit - tail_length - 1]} {message[-tail_length:]}"

    emotion = detect_emotion(model_message)
    intent = detect_intent(model_message)
    toxicity = detect_toxicity(model_message, strict=strict)
    if strict and (not emotion["score"] or not intent["confidence"]):
        raise RuntimeError("An analysis model did not return a prediction")

    severity = calculate_message_severity(message, emotion, intent, toxicity)
    traffic = classify_traffic_light(
        severity["message_severity"], severity["matched_signals"]
    )
    response = {
        "message": original_message,
        "language": language,
        "emotion": emotion["emotion"],
        "emotion_score": emotion["score"],
        "primary_category": intent["primary_category"],
        "intent_confidence": intent["confidence"],
        **toxicity,
        **severity,
        **traffic,
    }
    if model_character_limit is not None:
        response["model_excerpt"] = model_excerpt
    return response
