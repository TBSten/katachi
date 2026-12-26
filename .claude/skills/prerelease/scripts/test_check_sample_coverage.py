#!/usr/bin/env python3
"""check-sample-coverage.py のテスト。リポジトリの直下で: python3 -m unittest discover -s .claude/skills/prerelease/scripts -p 'test_*.py'"""
import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
_spec = importlib.util.spec_from_file_location("sample_coverage", Path(__file__).resolve().parent / "check-sample-coverage.py")
S = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(S)


def make_sample(root, name, files):
    base = Path(root) / "sample" / name
    base.mkdir(parents=True)
    (base / "settings.gradle.kts").write_text("", encoding="utf-8")
    for rel, text in files.items():
        f = base / rel
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(text, encoding="utf-8")


class SampleCoverageTest(unittest.TestCase):
    def test_counts_names_per_sample_and_skips_generated_files(self):
        with tempfile.TemporaryDirectory() as t:
            make_sample(t, "jvm", {
                "src/A.kt": "val a = layout { }\nval b = layout { }\n",
                "docs/generated.md": "layout layout layout\n",       # 生成物は数えない
                "snapshots/x.md": "layout\n",                          # 生成物は数えない
                "katachi-baseline.json": "layout\n",                   # 台帳は数えない
            })
            make_sample(t, "kmp", {"README.md": "no hits here\n"})
            idx = S.SampleIndex(Path(t))
            self.assertEqual(idx.names, ["jvm", "kmp"])
            self.assertEqual(idx.counts("layout"), {"jvm": 2, "kmp": 0})

    def test_member_form_ignores_plain_words(self):
        with tempfile.TemporaryDirectory() as t:
            make_sample(t, "jvm", {"A.kt": "val modules = 1\nx.modules\nmodules(1)\nthe modules of\n"})
            idx = S.SampleIndex(Path(t))
            self.assertEqual(idx.counts("modules", member=True)["jvm"], 2)  # `.modules` と `modules(` だけ
            self.assertEqual(idx.counts("modules")["jvm"], 4)

    def test_cli_surface(self):
        text = 'CommandSpec("doctor", options = listOf("--deps", "--lang"))\nCommandSpec(\n "lint"'
        commands, options = S.cli_surface(text)
        self.assertEqual(commands, {"doctor", "lint"})
        self.assertEqual(options, {"--deps", "--lang"})

    def test_state_claim_pattern(self):
        for line in ("まだ対応していません", "// TODO: replace", "will be added"):
            self.assertTrue(S.STATE_CLAIM.search(line), line)
        self.assertFalse(S.STATE_CLAIM.search("ordinary line"))

    def test_repository_has_four_samples(self):
        root = Path(__file__).resolve().parents[4]
        self.assertTrue({"jvm", "android", "kmp", "custom-processor"} <= set(S.samples(root)))


if __name__ == "__main__":
    unittest.main()
