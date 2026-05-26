from collections import Counter


def summarize_results(results):

    category_distribution = Counter(

        r["primary_category"]

        for r in results
    )

    emotion_distribution = Counter(

        r["emotion"]

        for r in results
    )

    return {

        "total_messages":
            len(results),

        "category_distribution":
            dict(category_distribution),

        "emotion_distribution":
            dict(emotion_distribution)
    }