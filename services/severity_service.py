def calculate_group_severity(

    analyses
):

    if len(analyses) == 0:

        return {

            "severity_score": 0,

            "severity_label": "Healthy"
        }

    avg_score = sum(

        a["message_severity"]

        for a in analyses

    ) / len(analyses)

    avg_score = round(
        float(avg_score),
        2
    )

    if avg_score < 30:

        label = "Healthy"

    elif avg_score < 60:

        label = "Monitor"

    else:

        label = "Critical"

    return {

        "severity_score":
            avg_score,

        "severity_label":
            label
    }