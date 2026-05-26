from sentence_transformers import (
    SentenceTransformer
)


embedding_model = SentenceTransformer(

    "BAAI/bge-small-en-v1.5"
)


def generate_embedding(message):

    try:

        embedding = embedding_model.encode(
            str(message)
        )

        return embedding.tolist()

    except Exception as e:

        print(e)

        return []