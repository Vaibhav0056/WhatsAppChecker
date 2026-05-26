from fastapi import FastAPI

from api.routes.analyze_message import (
    router as analyze_router
)

from api.routes.health import (
    router as health_router
)

app = FastAPI(

    title="EduPulse Intelligence API",

    version="1.0.0"
)

# -----------------------------------------
# ROUTES
# -----------------------------------------

app.include_router(

    analyze_router
)

app.include_router(

    health_router
)