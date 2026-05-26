def calculate_message_severity(

    message,

    emotion_result,

    intent_result,

    toxicity_result
):

    # -----------------------------------------------------
    # CLEAN MESSAGE
    # -----------------------------------------------------

    message = str(
        message
    ).lower()

    score = 0

    matched_signals = []

    # -----------------------------------------------------
    # EMOTION ANALYSIS
    # -----------------------------------------------------

    emotion = emotion_result.get(
        "emotion",
        "neutral"
    )

    emotion_weights = {

        "anger": 30,

        "fear": 20,

        "sadness": 15,

        "disappointment": 25,

        "surprise": 5,

        "neutral": 0,

        "joy": -20
    }

    emotion_score = emotion_weights.get(

        emotion,

        0
    )

    score += emotion_score

    if emotion_score > 0:

        matched_signals.append(
            emotion
        )

    # -----------------------------------------------------
    # INTENT ANALYSIS
    # -----------------------------------------------------

    category = intent_result.get(
        "primary_category",
        "general discussion"
    )

    intent_weights = {
        "general update": 0,

        "document submission": 0,

        "information sharing": 5,

        "neutral discussion": 0,

        "clarification request": 15,

        "support delay": 70,

        "urgent request": 40,

        "escalation": 90,

        "service dissatisfaction": 70,

        "accountability issue": 80,

        "team coordination issue": 60,

        "operational confusion": 50,

        "hostile complaint": 85,

        "reputational attack": 100,

        "trust breakdown": 95,

        "management criticism": 85,

        "legal escalation": 100,

        "general discussion": 0,

        "positive feedback": -20
    }

    intent_score = intent_weights.get(

        category,

        0
    )

    score += intent_score

    if intent_score > 0:

        matched_signals.append(
            category
        )

    # -----------------------------------------------------
    # TOXICITY ANALYSIS
    # -----------------------------------------------------

    toxicity = toxicity_result.get(
        "toxicity",
        0
    )

    insult = toxicity_result.get(
        "insult",
        0
    )

    threat = toxicity_result.get(
        "threat",
        0
    )

    severe = toxicity_result.get(
        "severe_toxicity",
        0
    )

    toxicity_score = (

        toxicity * 50 +

        insult * 40 +

        threat * 80 +

        severe * 80
    )

    score += toxicity_score

    # -----------------------------------------------------
    # TOXICITY SIGNALS
    # -----------------------------------------------------

    if toxicity > 0.35:

        matched_signals.append(
            "toxicity"
        )

    if insult > 0.25:

        matched_signals.append(
            "insult"
        )

    if threat > 0.15:

        matched_signals.append(
            "threat"
        )

    # -----------------------------------------------------
    # ORGANIZATIONAL RISK PATTERNS
    # -----------------------------------------------------

    escalation_patterns = [

        "ghost",

        "rescind offer",

        "no response",

        "still waiting",

        "decision",

        "confused",

        "clarification",

        "unprofessional",

        "miscommunication",

        "concern",

        "issue unresolved",

        "follow up",

        "waiting since",

        "no update",

        "management",

        "program decision",

        "offer issue",

        "communication issue",

        "delay",

        "unclear",

        "attend the program",

        "student concern",

        "fraud",

        "fake",

        "scam",

        "consumer court",

        "legal action",

        "mental harassment",

        "complaint",

        "refund",

        "terrible",

        "worst",

        "pathetic",

        "bad service",

        "poor management",

        "nobody cares"
    ]

    escalation_hits = 0

    for pattern in escalation_patterns:

        if pattern in message:

            escalation_hits += 1

            matched_signals.append(
                pattern
            )

    score += escalation_hits * 20

    # -----------------------------------------------------
    # CRITICAL OVERRIDE
    # -----------------------------------------------------

    critical_patterns = [

        "fraud",

        "scam",

        "consumer court",

        "legal action",

        "police complaint",

        "mental harassment",

        "refund immediately",

        "worst experience",

        "public complaint"
    ]

    if any(

        pattern in message

        for pattern in critical_patterns
    ):

        score = max(

            score,

            90
        )

        matched_signals.append(
            "critical escalation"
        )

    # -----------------------------------------------------
    # MESSAGE LENGTH ESCALATION
    # LONGER DETAILED COMPLAINTS
    # -----------------------------------------------------

    word_count = len(

        message.split()
    )

    if word_count > 80:

        score += 10

        matched_signals.append(
            "detailed escalation"
        )

    elif word_count > 150:

        score += 20

        matched_signals.append(
            "long-form complaint"
        )

    # -----------------------------------------------------
    # NORMALIZATION
    # -----------------------------------------------------

    score = min(

        round(score),

        100
    )

    score = max(
        score,
        0
    )

    # -----------------------------------------------------
    # SEVERITY LABELS
    # -----------------------------------------------------

    if score < 30:

        label = "Low"

    elif score < 60:

        label = "Moderate"

    elif score < 80:

        label = "High"

    else:

        label = "Critical"

    # -----------------------------------------------------
    # RETURN
    # -----------------------------------------------------

    return {

        "message_severity":
            score,

        "severity_label":
            label,

        "matched_signals":
            list(
                set(
                    matched_signals
                )
            )
    }