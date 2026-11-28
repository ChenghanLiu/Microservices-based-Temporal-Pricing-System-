"""Fail CI if tests fail or silently skip container-backed integration coverage."""
from pathlib import Path
import xml.etree.ElementTree as ET

totals = dict(tests=0, failures=0, errors=0, skipped=0)
reports = list(Path('services').glob('*/target/surefire-reports/TEST-*.xml'))
assert reports, 'No JUnit test reports were produced'
for path in reports:
    suite = ET.parse(path).getroot()
    for key in totals:
        totals[key] += int(suite.attrib.get(key, 0))
print(totals)
assert totals['tests'] > 0 and not any(totals[k] for k in ('failures', 'errors', 'skipped')), 'Every test must run and pass in CI; Docker is required'
