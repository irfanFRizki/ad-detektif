import json
import unittest


def parse_querylog(payload):
    data = json.loads(payload)
    if data.get("ok") is not True:
        raise ValueError("Query Log menolak permintaan")
    return [
        {
            "time": int(entry["time"]) * (1000 if int(entry["time"]) < 10_000_000_000 else 1),
            "host": entry.get("question", {}).get("host", ""),
            "client": entry.get("client", ""),
            "reason": entry.get("reason", ""),
        }
        for entry in data.get("entries", [])
    ]


def match(entries, started_at_ms, ended_at_ms, client_ip=None):
    return [
        entry for entry in entries
        if started_at_ms - 5000 <= entry["time"] <= ended_at_ms + 5000
        and (client_ip is None or entry["client"] == client_ip or entry["client"].startswith(f"{client_ip}:"))
    ]


def filter_apps(apps, query):
    term = query.strip().lower()
    return apps if not term else [
        app for app in apps if term in app[0].lower() or term in app[1].lower()
    ]


class QueryLogTest(unittest.TestCase):
    def test_installed_app_filter_matches_name_and_package_case_insensitively(self):
        apps = [("com.example.browser", "Example Browser"), ("org.chat", "Chat")]
        self.assertEqual(filter_apps(apps, "  EXAMPLE "), [apps[0]])
        self.assertEqual(filter_apps(apps, "ORG.CH"), [apps[1]])
        self.assertEqual(filter_apps(apps, "no-match"), [])
        self.assertEqual(filter_apps(apps, "  "), apps)

    def test_wrapper_parsing_and_time_client_filter(self):
        entries = parse_querylog(json.dumps({"ok": True, "entries": [
            {"time": 2000, "question": {"host": "ads.example", "type": "A"}, "client": "192.168.1.5", "reason": "blocked"},
            {"time": 2000, "question": {"host": "ok.example"}, "client": "192.168.1.6", "reason": "allowed"},
            {"time": 1, "question": {"host": "old.example"}, "client": "192.168.1.5"},
        ]}))
        self.assertEqual(entries[0]["host"], "ads.example")
        self.assertEqual([e["host"] for e in match(entries, 1_000_000, 3_000_000, "192.168.1.5")], ["ads.example"])

    def test_rejected_wrapper(self):
        with self.assertRaises(ValueError):
            parse_querylog('{"ok":false,"entries":[]}')

    def test_client_match_is_not_substring(self):
        entries = [{"time": 2000, "client": "192.168.1.50"}, {"time": 2000, "client": "192.168.1.5"}]
        self.assertEqual(match(entries, 0, 3000, "192.168.1.5"), [entries[1]])


if __name__ == "__main__":
    unittest.main()
