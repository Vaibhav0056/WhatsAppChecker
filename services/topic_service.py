from bertopic import BERTopic

from sentence_transformers import (
    SentenceTransformer
)


embedding_model = SentenceTransformer(

    "BAAI/bge-small-en-v1.5"
)

topic_model = BERTopic(

    embedding_model=embedding_model,

    verbose=False
)


def detect_topics(messages, *, strict=False):

    try:

        filtered = []

        for msg in messages:

            if isinstance(msg, str):

                msg = msg.strip()

                if len(msg) > 3:

                    filtered.append(msg)

        if len(filtered) < 7:
            return []

        topics, probs = (
            topic_model.fit_transform(
                filtered
            )
        )

        info = (
            topic_model.get_topic_info()
        )

        results = []

        for _, row in info.iterrows():

            topic_id = row["Topic"]

            if topic_id == -1:
                continue

            topic_words = topic_model.get_topic(
                topic_id
            )

            representation = [

                w[0]

                for w in topic_words[:10]
            ]

            docs = (
                topic_model.get_representative_docs(
                    topic_id
                )
            )

            results.append({

                "Topic":
                    int(topic_id),

                "Count":
                    int(row["Count"]),

                "Name":
                    str(row["Name"]),

                "Representation":
                    representation,

                "Representative_Docs":
                    docs[:3]
            })

        return results

    except Exception as e:

        if strict:
            raise

        print(e)

        return []