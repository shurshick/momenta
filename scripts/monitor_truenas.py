"""Run as a TrueNAS cron job every five minutes from a private ops directory."""

import json
import os
import subprocess
import sys
import time
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import urlopen

WRITES = {"PutObject", "CreateMultipartUpload", "UploadPart", "CompleteMultipartUpload"}


def audit_summary(path, request_id, since):
    delivered = False
    errors = 0
    for log in (path.with_suffix(".jsonl.1"), path):
        if not log.exists() or log.stat().st_mtime < since:
            continue
        with log.open() as stream:
            for line in stream:
                event = json.loads(line)
                if event["time"] < since * 1000:
                    continue
                api = event["api"]
                if request_id and event.get("requestID") == request_id:
                    delivered = True
                if api["name"].split(":")[-1] in WRITES and int(api["status_code"]) >= 400:
                    errors += 1
    return delivered, errors


def main():
    import syslog

    os.umask(0o077)
    directory = Path(__file__).resolve().parent
    audit = directory.parent / "audit/rustfs-events.jsonl"
    state = {"timestamp": int(time.time())}
    s3 = "http://127.0.0.1:9010"
    for name, url in (("api", "http://127.0.0.1:8010/ready"), ("rustfs", s3 + "/health/ready")):
        try:
            with urlopen(url, timeout=5) as response:
                state[name] = response.status == 200
        except OSError:
            state[name] = False

    request_id = None
    try:
        with urlopen(s3 + "/momenta-media?list-type=2&max-keys=0", timeout=5):
            pass
    except HTTPError as exc:
        if exc.code == 403:
            request_id = exc.headers.get("x-amz-request-id")
    except OSError:
        pass
    state["listing_denied"] = bool(request_id)
    for _ in range(12):
        if request_id:
            time.sleep(2)
        delivered, errors = audit_summary(audit, request_id, state["timestamp"] - 360)
        if delivered or not request_id:
            break
    state.update(audit=delivered, upload_errors=errors)
    worker = subprocess.run(
        ["docker", "inspect", "-f", "{{.State.Running}}", "momenta-worker"],
        timeout=10, capture_output=True, text=True,
    )
    state["worker"] = worker.stdout.strip() == "true"
    state["ok"] = not errors and all(
        state[key] for key in ("api", "rustfs", "listing_denied", "audit", "worker")
    )
    payload = json.dumps(state)
    temp = directory / "monitor.tmp"
    temp.write_text(payload + "\n")
    temp.replace(directory / "monitor.json")
    print(payload)
    if not state["ok"]:
        syslog.syslog(syslog.LOG_ERR, "momenta " + payload)
        return 1
    return 0


if __name__ == "__main__":
    import syslog

    try:
        sys.exit(main())
    except Exception as exc:
        syslog.syslog(syslog.LOG_ERR, "momenta monitor failed: " + type(exc).__name__)
        raise
