from detoxify import Detoxify

# ---------------------------------------------------------
# LOAD MODEL
# ---------------------------------------------------------

toxicity_model = Detoxify(
    "original"
)

# ---------------------------------------------------------
# SINGLE MESSAGE
# ---------------------------------------------------------

def detect_toxicity(

    message,
    *,
    strict=False
):

    try:

        result = toxicity_model.predict(

            str(message)
        )

        return {

            "toxicity":
                round(

                    float(
                        result[
                            "toxicity"
                        ]
                    ),

                    3
                ),

            "severe_toxicity":
                round(

                    float(
                        result[
                            "severe_toxicity"
                        ]
                    ),

                    3
                ),

            "insult":
                round(

                    float(
                        result[
                            "insult"
                        ]
                    ),

                    3
                ),

            "threat":
                round(

                    float(
                        result[
                            "threat"
                        ]
                    ),

                    3
                )
        }

    except Exception as e:

        if strict:
            raise

        print(e)

        return {

            "toxicity": 0.0,

            "severe_toxicity": 0.0,

            "insult": 0.0,

            "threat": 0.0
        }