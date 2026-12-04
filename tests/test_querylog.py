import json
import re
import unittest


def parse_querylog(payload):
    data = json.loads(payload)
    if data.get("ok") is not True:
        raise ValueError("Query Log menolak permintaan")
    return [
        {
            "time": int(entry["time"]) * (1000 if int(entry["time"]) < 10_000_000_000 else 1),
            "host": entry.get("question", {}).get("host", ""),
            "type": entry.get("question", {}).get("type", ""),
            "client": entry.get("client", ""),
            "reason": entry.get("reason", ""),
            "rules": entry.get("rules", []),
            "service_name": entry.get("service_name", ""),
            "upstream": entry.get("upstream", ""),
            "status": entry.get("status", ""),
            "elapsedMs": entry.get("elapsedMs", "0"),
        }
        for entry in data.get("entries", [])
    ]


def match(entries, started_at_ms, ended_at_ms, client_ip=None):
    return [
        entry for entry in entries
        if started_at_ms - 5000 <= entry["time"] <= ended_at_ms + 5000
        and (client_ip is None or entry["client"] == client_ip or entry["client"].startswith(f"{client_ip}:"))
    ]


def normalize_router_url(value):
    value = value.strip()
    if not value or any(token in value for token in ("://", "/", "?", "#", "@")):
        raise ValueError("IP/host only")
    from urllib.parse import urlsplit
    parsed = urlsplit("http://" + value)
    if not parsed.hostname or parsed.path or parsed.query or parsed.fragment or parsed.username:
        raise ValueError("Invalid router host")
    return "http://" + parsed.netloc


def is_blocked(reason):
    return reason.lower().startswith("filtered") or "block" in reason.lower()


def rule_domain(rule):
    for candidate in rule.split("; "):
        if "@@" in candidate:
            continue
        match = re.search(r"\|\|([a-z0-9_-]+(?:\.[a-z0-9_-]+)+)\^", candidate, re.I)
        if not match:
            match = re.search(r"(?im)^\s*(?:0\.0\.0\.0|127\.0\.0\.1)\s+([a-z0-9_-]+(?:\.[a-z0-9_-]+)+)(?:\s|$)", candidate)
        if match:
            return match.group(1)
    return ""


def rendered_domain(host, rules):
    target = rule_domain(rules)
    return host or (f"{target} (dari rule)" if target else "—")


def filter_apps(apps, query):
    term = query.strip().lower()
    return apps if not term else [
        app for app in apps if term in app[0].lower() or term in app[1].lower()
    ]


class QueryLogTest(unittest.TestCase):
    def test_actual_report_values_have_rule_domain_only_provenance(self):
        records = (
            ("FilteredBlackList", "0.0.0.0 c.amazon-adsystem.com", "c.amazon-adsystem.com (dari rule)"),
            ("FilteredBlackList", "||mads.amazon-adsystem.com^", "mads.amazon-adsystem.com (dari rule)"),
            ("FilteredBlackList", "||pangle.io^", "pangle.io (dari rule)"),
            ("FilteredBlackList", "||applovin.com^", "applovin.com (dari rule)"),
            ("FilteredBlackList", "||googleads.g.doubleclick.net^", "googleads.g.doubleclick.net (dari rule)"),
            ("NotFilteredWhiteList", "@@||googleapis.com^$important", "—"),
        )
        for reason, rule, expected in records:
            with self.subTest(reason=reason, rule=rule):
                self.assertEqual(rendered_domain("", rule), expected)
        self.assertEqual(rendered_domain("api.example", "||applovin.com^"), "api.example")
        self.assertEqual(rendered_domain("", "||applovin.com^"), "applovin.com (dari rule)")
        self.assertNotEqual(rendered_domain("", "||applovin.com^"), "applovin.com")
        self.assertEqual(rule_domain("127.0.0.1 ads.example test"), "ads.example")
        self.assertEqual(rule_domain("@@||googleapis.com^$important; ||pangle.io^"), "pangle.io")
        self.assertFalse(is_blocked("NotFilteredWhiteList"))
        self.assertTrue(is_blocked("FilteredBlackList"))
        self.assertEqual(rendered_domain("", ""), "—")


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

    def test_parser_preserves_dns_and_rule_details_for_report(self):
        entries = parse_querylog(json.dumps({"ok": True, "entries": [{
            "time": 2_000, "question": {"host": "ads.example", "type": "A"},
            "client": "192.168.1.5", "reason": "FilteredBlackList",
            "rules": [{"text": "||ads.example^", "filter": "Filter 1"}],
            "service_name": "Ads", "upstream": "https://dns.example/dns-query",
            "status": "NOERROR", "elapsedMs": "2.5",
        }]}))
        self.assertEqual(entries[0]["host"], "ads.example")
        self.assertEqual(entries[0]["type"], "A")
        self.assertEqual(entries[0]["rules"][0]["text"], "||ads.example^")
        self.assertEqual(entries[0]["service_name"], "Ads")
        self.assertEqual(entries[0]["upstream"], "https://dns.example/dns-query")
        self.assertEqual(entries[0]["status"], "NOERROR")
        self.assertEqual(entries[0]["elapsedMs"], "2.5")

    def test_router_host_normalization_and_validation(self):
        self.assertEqual(normalize_router_url(" 192.168.1.1:8080 "), "http://192.168.1.1:8080")
        self.assertEqual(normalize_router_url("router.lan"), "http://router.lan")
        for invalid in ("", "http://router", "router/path", "router?q=1", "user@router"):
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                normalize_router_url(invalid)

    def test_allowed_classification_is_carefully_labeled(self):
        self.assertTrue(is_blocked("FilteredBlackList"))
        self.assertTrue(is_blocked("filtered"))
        self.assertFalse(is_blocked("NotFilteredNotFound"))
        self.assertFalse(is_blocked("allowed"))

    def test_rejected_wrapper(self):
        with self.assertRaises(ValueError):
            parse_querylog('{"ok":false,"entries":[]}')

    def test_client_match_is_not_substring(self):
        entries = [{"time": 2000, "client": "192.168.1.50"}, {"time": 2000, "client": "192.168.1.5"}]
        self.assertEqual(match(entries, 0, 3000, "192.168.1.5"), [entries[1]])


if __name__ == "__main__":
    unittest.main()
