import base64
import json
import os
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

PACKAGE_NAME = "pk.woodyard"


def b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def request_json(method, url, token=None, body=None, form=None):
    headers = {"Accept": "application/json"}
    data = None
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    elif form is not None:
        data = urllib.parse.urlencode(form).encode("utf-8")
        headers["Content-Type"] = "application/x-www-form-urlencoded"

    request = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            payload = response.read().decode("utf-8")
            return json.loads(payload) if payload else {}
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")[:2000]
        raise SystemExit(f"Google API {method} {url} failed ({error.code}): {detail}") from error


def access_token(service_account):
    now = int(time.time())
    token_uri = service_account.get("token_uri") or "https://oauth2.googleapis.com/token"
    header = {"alg": "RS256", "typ": "JWT"}
    claims = {
        "iss": service_account["client_email"],
        "scope": "https://www.googleapis.com/auth/androidpublisher",
        "aud": token_uri,
        "iat": now,
        "exp": now + 3600,
    }
    signing_input = ".".join(
        [
            b64url(json.dumps(header, separators=(",", ":")).encode("utf-8")),
            b64url(json.dumps(claims, separators=(",", ":")).encode("utf-8")),
        ]
    )

    key_path = None
    try:
        with tempfile.NamedTemporaryFile("w", delete=False) as key_file:
            key_path = key_file.name
            os.chmod(key_path, 0o600)
            key_file.write(service_account["private_key"])
        signature = subprocess.run(
            ["openssl", "dgst", "-sha256", "-sign", key_path],
            input=signing_input.encode("ascii"),
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            check=True,
        ).stdout
    finally:
        if key_path:
            os.unlink(key_path)

    assertion = f"{signing_input}.{b64url(signature)}"
    token = request_json(
        "POST",
        token_uri,
        form={
            "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
            "assertion": assertion,
        },
    )
    if not token.get("access_token"):
        raise SystemExit("Google OAuth token response did not contain an access token")
    return token["access_token"]


service_account = json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"])
token = access_token(service_account)
base_url = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PACKAGE_NAME}"
edit = request_json("POST", f"{base_url}/edits", token=token, body={})
edit_id = edit.get("id")
if not edit_id:
    raise SystemExit("Google Play edit response did not contain an edit ID")

try:
    bundles = request_json("GET", f"{base_url}/edits/{edit_id}/bundles", token=token)
    play_codes = [
        int(bundle["versionCode"])
        for bundle in bundles.get("bundles", [])
        if str(bundle.get("versionCode", "")).isdigit()
    ]
finally:
    try:
        request_json("DELETE", f"{base_url}/edits/{edit_id}", token=token)
    except SystemExit as error:
        print(f"::warning::Could not delete the read-only Play edit: {error}")

latest_code = max(play_codes, default=0)
version_code = latest_code + 1
print(f"Internal testing version code: {latest_code} -> {version_code}")
with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
    output.write(f"version_code={version_code}\n")
