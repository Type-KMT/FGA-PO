"""Print JUnit counts without publishing individual test data."""
from pathlib import Path
import xml.etree.ElementTree as ET

MODULES = {
    "scripts": "test",
    "app": "testCiUnitTest",
    "prefs": "testCiUnitTest",
}
print("## Host JUnit evidence")
for module, task in MODULES.items():
    xmls = list(Path(module, "build", "test-results", task).glob("TEST-*.xml"))
    if not xmls:
        print(f"- {module}: no XML result recorded (not verified).")
        continue
    totals = {key: 0 for key in ("tests", "failures", "errors", "skipped")}
    for path in xmls:
        root = ET.parse(path).getroot()
        for key in totals:
            totals[key] += int(root.get(key, "0"))
    print(f"- {module}: {len(xmls)} suites; " +
          ", ".join(f"{key}={value}" for key, value in totals.items()))

print("\n## Android lint evidence")
for module in ("app", "prefs"):
    reports = list(Path(module, "build", "reports").glob("lint-results*.xml"))
    if not reports:
        print(f"- {module}: lint XML not recorded (not verified).")
        continue
    for path in sorted(reports):
        root = ET.parse(path).getroot()
        severity = {}
        for issue in root.findall("issue"):
            level = issue.get("severity", "UNKNOWN")
            severity[level] = severity.get(level, 0) + 1
        print(f"- {module}/{path.name}: {severity or 'no issues'}")
print("Lint return code is not a zero-issues assertion (upstream abortOnError=false).")
