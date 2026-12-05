"""Mirror the Pages homepage for repository-root publishing and local preview."""
from pathlib import Path
import re

project = Path(__file__).resolve().parents[1]
page = (project / "docs" / "index.html").read_text(encoding="utf-8")
page = re.sub(r'\b(href|src)="(assets/|downloads/)', r'\1="docs/\2', page)
(project / "index.html").write_text(page, encoding="utf-8")
