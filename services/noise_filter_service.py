NOISE_PATTERNS = [

    "message deleted",
    "image omitted",
    "video omitted",
    "audio omitted",
    "document omitted",
    "sticker omitted",
    "gif omitted",
    "missed voice call",
    "end-to-end encrypted",
    "created this group",
    "joined using a group link"
]


def is_noise_message(message):

    msg = str(message).lower()

    for pattern in NOISE_PATTERNS:

        if pattern in msg:

            return True

    if len(msg.strip()) <= 1:

        return True

    return False