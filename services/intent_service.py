from transformers import pipeline

# ---------------------------------------------------------
# LOAD INTENT CLASSIFIER
# ---------------------------------------------------------

intent_classifier = pipeline(

    "zero-shot-classification",

    model="MoritzLaurer/mDeBERTa-v3-base-mnli-xnli"
)

# ---------------------------------------------------------
# LABELS
# ---------------------------------------------------------

LABELS = [

    # -----------------------------------------------------
    # SAFE / NORMAL COMMUNICATION
    # -----------------------------------------------------

    "general update",

    "document submission",

    "information sharing",

    "neutral discussion",

    "positive feedback",

    "clarification request",

    # -----------------------------------------------------
    # OPERATIONAL CONCERNS
    # -----------------------------------------------------

    "support delay",

    "urgent request",

    "service dissatisfaction",

    "accountability issue",

    "team coordination issue",

    "operational confusion",

    # -----------------------------------------------------
    # HIGH ESCALATION
    # -----------------------------------------------------

    "hostile complaint",

    "reputational attack",

    "trust breakdown",

    "management criticism",

    "legal escalation",

    "escalation"
]

# ---------------------------------------------------------
# SINGLE MESSAGE INTENT DETECTION
# ---------------------------------------------------------

def detect_intent(

    message
):

    try:

        result = intent_classifier(

            str(message),

            LABELS,

            multi_label=False
        )

        return {

            "primary_category":
                result["labels"][0],

            "confidence":
                round(

                    float(
                        result["scores"][0]
                    ),

                    3
                )
        }

    except Exception as e:

        print(e)

        return {

            "primary_category":
                "neutral discussion",

            "confidence":
                0.0
        }

# ---------------------------------------------------------
# BATCH INTENT DETECTION
# ---------------------------------------------------------

def batch_detect_intent(

    messages
):

    final_results = []

    try:

        for message in messages:

            result = intent_classifier(

                str(message),

                LABELS,

                multi_label=False
            )

            final_results.append({

                "primary_category":
                    result["labels"][0],

                "confidence":
                    round(

                        float(
                            result["scores"][0]
                        ),

                        3
                    )
            })

    except Exception as e:

        print(e)

        for _ in messages:

            final_results.append({

                "primary_category":
                    "neutral discussion",

                "confidence":
                    0.0
            })

    return final_results