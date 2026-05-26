import os

from dotenv import load_dotenv

from fastapi import HTTPException

from fastapi import Depends

from fastapi.security import HTTPBearer

from fastapi.security import HTTPAuthorizationCredentials

# ---------------------------------------------------------
# LOAD ENV
# ---------------------------------------------------------

load_dotenv()

API_KEY = os.getenv(
    "API_KEY"
)

# ---------------------------------------------------------
# BEARER SECURITY
# ---------------------------------------------------------

security = HTTPBearer()

# ---------------------------------------------------------
# VERIFY API KEY
# ---------------------------------------------------------

def verify_api_key(

    credentials: HTTPAuthorizationCredentials = Depends(
        security
    )
):

    token = credentials.credentials

    if token != API_KEY:

        raise HTTPException(

            status_code=401,

            detail="Invalid API Key"
        )

    return token