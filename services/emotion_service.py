from transformers import pipeline

# ---------------------------------------------------------
# LOAD EMOTION MODEL
# ---------------------------------------------------------

emotion_classifier = pipeline(

    "text-classification",

    model="j-hartmann/emotion-english-distilroberta-base",

    top_k=1
)

# ---------------------------------------------------------
# SINGLE MESSAGE EMOTION DETECTION
# ---------------------------------------------------------

def detect_emotion(

    message
):

    try:

        result = emotion_classifier(

            str(message),
            truncation=True
        )[0][0]

        return {

            "emotion":
                result["label"],

            "score":
                round(

                    float(
                        result["score"]
                    ),

                    3
                )
        }

    except Exception as e:

        print(e)

        return {

            "emotion":
                "neutral",

            "score":
                0.0
        }

# ---------------------------------------------------------
# BATCH MESSAGE EMOTION DETECTION
# ---------------------------------------------------------

def batch_detect_emotion(

    messages
):

    try:

        results = emotion_classifier(

            [str(m) for m in messages],

            batch_size=32,
            truncation=True
        )

        final_results = []

        for r in results:

            prediction = r[0]

            final_results.append({

                "emotion":
                    prediction["label"],

                "score":
                    round(

                        float(
                            prediction["score"]
                        ),

                        3
                    )
            })

        return final_results

    except Exception as e:

        print(e)

        return [

            {

                "emotion":
                    "neutral",

                "score":
                    0.0
            }

            for _ in messages
        ]
