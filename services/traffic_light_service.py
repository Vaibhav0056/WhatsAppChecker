def classify_traffic_light(

    severity_score,

    matched_signals
):

    matched_signals = [

        s.lower()

        for s in matched_signals
    ]

    # -----------------------------------------------------
    # CRITICAL CONDITIONS
    # -----------------------------------------------------

    critical_signals = [

        "reputational attack",

        "legal escalation",

        "trust breakdown",

        "hostile complaint",

        "critical escalation"
    ]

    if any(

        signal in matched_signals

        for signal in critical_signals
    ):

        return {

            "traffic_light": "RED",

            "priority":
                "Immediate Attention Required"
        }

    # -----------------------------------------------------
    # SCORE-BASED CLASSIFICATION
    # -----------------------------------------------------

    if severity_score >= 60:

        return {

            "traffic_light": "RED",

            "priority":
                "Immediate Attention Required"
        }

    elif severity_score >= 30:

        return {

            "traffic_light": "YELLOW",

            "priority":
                "Monitor Closely"
        }

    else:

        return {

            "traffic_light": "GREEN",

            "priority":
                "Healthy"
        }