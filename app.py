from pathlib import Path
import tempfile

import streamlit as st
import pandas as pd
import plotly.express as px

from parser.whatsapp_parser import (
    parse_whatsapp_chat
)

from services.preprocessing_service import (
    clean_text
)

from services.noise_filter_service import (
    is_noise_message
)

from services.emotion_service import (
    batch_detect_emotion
)

from services.intent_service import (
    batch_detect_intent
)

from services.toxicity_service import detect_toxicity

from services.topic_service import (
    detect_topics
)

from services.message_severity_service import (
    calculate_message_severity
)

from services.severity_service import (
    calculate_group_severity
)

from services.analytics_service import (
    summarize_results
)

from services.traffic_light_service import (
    classify_traffic_light
)

# -------------------------------------------------
# PAGE CONFIG
# -------------------------------------------------

st.set_page_config(

    page_title="EduPulse Intelligence",

    layout="wide"
)

st.title(
    "EduPulse Intelligence Platform"
)

st.markdown(
    """
    AI-Powered Organizational Escalation Intelligence System
    """
)

# -------------------------------------------------
# FILE UPLOAD
# -------------------------------------------------

uploaded_file = st.file_uploader(

    "Upload WhatsApp Export (.txt)"
)

# -------------------------------------------------
# MAIN PIPELINE
# -------------------------------------------------

if uploaded_file:

    with st.spinner(

        "Loading WhatsApp chat..."
    ):

        with tempfile.NamedTemporaryFile(

            delete=False
        ) as tmp:

            tmp.write(
                uploaded_file.read()
            )

            temp_path = tmp.name

        # -----------------------------------------
        # PARSE CHAT
        # -----------------------------------------

        try:
            df = parse_whatsapp_chat(temp_path)
        finally:
            Path(temp_path).unlink()

        if df.empty:

            st.error(
                "No messages parsed"
            )

            st.stop()

        if "message" not in df.columns:

            st.error(
                "Parser failed"
            )

            st.stop()

        st.success(
            f"Parsed {len(df)} messages"
        )

        # -----------------------------------------
        # CLEAN TEXT
        # -----------------------------------------

        df["clean_message"] = df[
            "message"
        ].apply(clean_text)

        # -----------------------------------------
        # FILTER NOISE
        # -----------------------------------------

        messages = []

        for msg in df[
            "clean_message"
        ].tolist():

            msg = str(msg)

            if not is_noise_message(
                msg
            ):

                if len(msg.strip()) > 2:

                    messages.append(msg)

        st.write(
            f"Processing {len(messages)} valid messages..."
        )

        if len(messages) == 0:

            st.error(
                "No valid messages after filtering"
            )

            st.stop()

    # -------------------------------------------------
    # NLP PIPELINE
    # -------------------------------------------------

    progress_bar = st.progress(0)

    # -----------------------------------------
    # EMOTION DETECTION
    # -----------------------------------------

    st.write(
        "Running emotion detection..."
    )

    emotion_results = (
        batch_detect_emotion(
            messages
        )
    )

    progress_bar.progress(25)

    # -----------------------------------------
    # INTENT DETECTION
    # -----------------------------------------

    st.write(
        "Running intent classification..."
    )

    intent_results = (
        batch_detect_intent(
            messages
        )
    )

    progress_bar.progress(50)

    # -----------------------------------------
    # MESSAGE ANALYSIS
    # -----------------------------------------

    st.write(
        "Calculating escalation severity..."
    )

    analyses = []

    for idx in range(len(messages)):

        message = messages[idx]

        emotion_result = (
            emotion_results[idx]
        )

        intent_result = (
            intent_results[idx]
        )

        severity = (
            calculate_message_severity(

                message,

                emotion_result,
                intent_result,
                detect_toxicity(message),
            )
        )

        traffic_result = (
            classify_traffic_light(

                severity[
                    "message_severity"
                ],

                severity[
                    "matched_signals"
                ]
            )
        )

        analysis = {

            "message":
                message,

            "emotion":
                emotion_result[
                    "emotion"
                ],

            "emotion_score":
                emotion_result[
                    "score"
                ],

            "primary_category":
                intent_result[
                    "primary_category"
                ],

            "intent_confidence":
                intent_result[
                    "confidence"
                ],

            "message_severity":
                severity[
                    "message_severity"
                ],

            "severity_label":
                severity[
                    "severity_label"
                ],

            "matched_signals":
                severity[
                    "matched_signals"
                ],

            "traffic_light":
                traffic_result[
                    "traffic_light"
                ],

            "priority":
                traffic_result[
                    "priority"
                ]
        }

        analyses.append(
            analysis
        )

    progress_bar.progress(70)

    # -------------------------------------------------
    # TOPIC MODELING
    # -------------------------------------------------

    st.write(
        "Running topic modeling..."
    )

    topic_messages = [

        m for m in messages

        if len(m.split()) > 6
    ]

    topics = detect_topics(
        topic_messages[:300]
    )

    progress_bar.progress(85)

    # -------------------------------------------------
    # ANALYTICS
    # -------------------------------------------------

    analytics = summarize_results(
        analyses
    )

    # -------------------------------------------------
    # GROUP SEVERITY
    # -------------------------------------------------

    group_severity = (
        calculate_group_severity(
            analyses
        )
    )

    progress_bar.progress(100)

    st.success(
        "Analysis completed"
    )

    # -------------------------------------------------
    # GROUP OVERVIEW
    # -------------------------------------------------

    st.header(
        "Group Escalation Intelligence"
    )

    col1, col2 = st.columns(2)

    with col1:

        st.metric(

            "Group Severity Score",

            f"{group_severity['severity_score']} / 100"
        )

    with col2:

        st.metric(

            "Risk Level",

            group_severity[
                "severity_label"
            ]
        )

    # -------------------------------------------------
    # RESULTS TABLE
    # -------------------------------------------------

    results_df = pd.DataFrame(
        analyses
    )
else:
    st.stop()

# -------------------------------------------------
# MESSAGE TABLE
# -------------------------------------------------

st.header(
    "Message-Level Analysis"
)

# ---------------------------------------------
# COLOR FUNCTION
# ---------------------------------------------

def color_traffic_light(row):

    traffic = row["traffic_light"]

    if traffic == "RED":

        return [

            "background-color: #ff4b4b; color: white"
        ] * len(row)

    elif traffic == "YELLOW":

        return [

            "background-color: #ffe066; color: black"
        ] * len(row)

    else:

        return [

            "background-color: #69db7c; color: black"
        ] * len(row)

# ---------------------------------------------
# STYLED DATAFRAME
# ---------------------------------------------

styled_df = results_df.style.apply(

    color_traffic_light,

    axis=1
)

st.dataframe(

    styled_df,

    use_container_width=True
)
