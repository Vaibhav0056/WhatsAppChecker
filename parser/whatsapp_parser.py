import re
import pandas as pd


def clean_unicode(text):

    return (

        text
        .replace("\u202f", " ")
        .replace("\u200e", "")
        .replace("\u2068", "")
        .replace("\u2069", "")
        .strip()
    )


IOS_PATTERN = re.compile(

    r"^\[(\d{1,2}/\d{1,2}/\d{2,4}),\s(.+?)\]\s([^:]+):\s(.*)"
)


ANDROID_PATTERN = re.compile(

    r"^(\d{1,2}/\d{1,2}/\d{2,4}),\s(.+?)\s-\s([^:]+):\s(.*)"
)


def parse_whatsapp_chat(file_path):

    messages = []

    current_message = None

    with open(

        file_path,

        "r",

        encoding="utf-8"

    ) as file:

        lines = file.readlines()

    for line in lines:

        line = clean_unicode(line)

        ios_match = IOS_PATTERN.match(line)

        android_match = ANDROID_PATTERN.match(line)

        match = ios_match or android_match

        if match:

            # save previous message
            if current_message:

                messages.append(
                    current_message
                )

            current_message = {

                "date":
                    match.group(1),

                "time":
                    match.group(2),

                "sender":
                    match.group(3),

                "message":
                    match.group(4)
            }

        else:

            # multiline continuation
            if current_message:

                current_message[
                    "message"
                ] += " " + line

    if current_message:

        messages.append(
            current_message
        )

    df = pd.DataFrame(
        messages
    )

    return df