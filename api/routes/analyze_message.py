from fastapi import APIRouter

from fastapi import Depends

from pydantic import BaseModel

from services.language_service import (
    detect_language
)

from api.security import (
    verify_api_key
)

from services.preprocessing_service import (
    clean_text
)

from services.emotion_service import (
    detect_emotion
)

from services.intent_service import (
    detect_intent
)

from services.toxicity_service import (
    detect_toxicity
)

from services.message_severity_service import (
    calculate_message_severity
)

from services.traffic_light_service import (
    classify_traffic_light
)

router = APIRouter()


# ---------------------------------------------------------
# REQUEST MODEL
# ---------------------------------------------------------

class MessageRequest(

    BaseModel
):

    message: str


# ---------------------------------------------------------
# ANALYZE MESSAGE ENDPOINT
# ---------------------------------------------------------

@router.post("/analyze-message")

def analyze_message(

    request: MessageRequest,

    _: str = Depends(
        verify_api_key
    )
):

    try:

        # -------------------------------------------------
        # CLEAN MESSAGE
        # -------------------------------------------------

        message = clean_text(

            request.message
        )
        # -------------------------------------------------
        # LANGUAGE DETECTION
        # -------------------------------------------------

        language = detect_language(

            message
        )
        # -------------------------------------------------
        # EMOTION DETECTION
        # -------------------------------------------------

        emotion_result = (

            detect_emotion(
                message
            )
        )

        # -------------------------------------------------
        # INTENT DETECTION
        # -------------------------------------------------

        intent_result = (

            detect_intent(
                message
            )
        )

        # -------------------------------------------------
        # TOXICITY DETECTION
        # -------------------------------------------------

        toxicity_result = (

            detect_toxicity(
                message
            )
        )

        # -------------------------------------------------
        # SEVERITY ENGINE
        # -------------------------------------------------

        severity = (

            calculate_message_severity(

                message,

                emotion_result,

                intent_result,

                toxicity_result
            )
        )

        # -------------------------------------------------
        # TRAFFIC LIGHT
        # -------------------------------------------------

        traffic_result = (

            classify_traffic_light(

                severity[
                    "message_severity"
                ],

                severity[
                    "matched_signals"
                ]
            )
        )

        # -------------------------------------------------
        # FINAL RESPONSE
        # -------------------------------------------------

        return {

            # ---------------------------------------------
            # ORIGINAL MESSAGE
            # ---------------------------------------------

            "message":
                request.message,
            "language":
                language,

            # ---------------------------------------------
            # EMOTION
            # ---------------------------------------------

            "emotion":
                emotion_result[
                    "emotion"
                ],

            "emotion_score":
                emotion_result[
                    "score"
                ],

            # ---------------------------------------------
            # INTENT
            # ---------------------------------------------

            "primary_category":
                intent_result[
                    "primary_category"
                ],

            "intent_confidence":
                intent_result[
                    "confidence"
                ],

            # ---------------------------------------------
            # TOXICITY
            # ---------------------------------------------

            "toxicity":
                toxicity_result[
                    "toxicity"
                ],

            "severe_toxicity":
                toxicity_result[
                    "severe_toxicity"
                ],

            "insult":
                toxicity_result[
                    "insult"
                ],

            "threat":
                toxicity_result[
                    "threat"
                ],

            # ---------------------------------------------
            # SEVERITY
            # ---------------------------------------------

            "message_severity":
                severity[
                    "message_severity"
                ],

            "severity_label":
                severity[
                    "severity_label"
                ],

            "matched_signals":
                severity[
                    "matched_signals"
                ],

            # ---------------------------------------------
            # TRAFFIC LIGHT
            # ---------------------------------------------

            "traffic_light":
                traffic_result[
                    "traffic_light"
                ],

            "priority":
                traffic_result[
                    "priority"
                ]
        }

    except Exception as e:

        return {

            "error":
                str(e)
        }