import json
import time

from scripts.monitor_truenas import audit_summary


def test_audit_correlates_request_and_counts_recent_write_failures(tmp_path):
    log = tmp_path / "events.jsonl"
    since = int(time.time()) - 60

    def event(name, code, offset=0):
        return json.dumps({
            "requestID": name,
            "time": (since + offset) * 1000,
            "api": {"name": "s3:" + name, "status_code": code},
        }) + "\n"

    log.with_suffix(".jsonl.1").write_text(event("ListBucket", 403) + event("PutObject", 500))
    log.write_text(event("UploadPart", 403) + event("PutObject", 200) + event("PutObject", 500, -1))
    assert audit_summary(log, "ListBucket", since) == (True, 2)
    assert audit_summary(log, "other", since) == (False, 2)
