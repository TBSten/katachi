"""Tests of preview_diff_comment.py: which PNGs it lists and the comment it writes."""
import tempfile
import unittest
from pathlib import Path

import preview_diff_comment as m


def url(kind, name):
    return f"https://example.test/{kind}/{name}"


class ChangesTest(unittest.TestCase):
    def test_changed_new_and_missing_from_the_report_folders(self):
        with tempfile.TemporaryDirectory() as tmp:
            report = Path(tmp)
            for kind, names in {
                "base": ["a.png", "gone.png"],
                "actual": ["a.png", "added.png"],
                "diff": ["a.png"],
            }.items():
                (report / kind).mkdir()
                for name in names:
                    (report / kind / name).write_bytes(b"")
            self.assertEqual(
                [("a.png", "changed"), ("added.png", "new"), ("gone.png", "missing")],
                m.changes(report),
            )


class CommentBodyTest(unittest.TestCase):
    def test_a_row_per_png_with_base_diff_and_actual(self):
        body = m.comment_body(
            [("a.png", "changed"), ("added.png", "new"), ("gone.png", "missing")],
            url, "0123456789abcdef", "fedcba9876543210", "https://run",
        )
        self.assertTrue(body.startswith(m.MARKER))
        self.assertIn("| PNG | base | diff | actual |", body)
        self.assertIn('| `a.png`<br>changed | <img src="https://example.test/base/a.png" width="220"> '
                      '| <img src="https://example.test/diff/a.png" width="220"> '
                      '| <img src="https://example.test/actual/a.png" width="220"> |', body)
        self.assertIn('| `added.png`<br>new | — | — | <img src="https://example.test/actual/added.png"', body)
        self.assertIn('| `gone.png`<br>missing | <img src="https://example.test/base/gone.png" width="220"> | — | — |', body)
        self.assertIn("base `fedcba9876`", body)

    def test_rows_past_the_limit_go_into_a_fold(self):
        rows = [(f"p{i:02}.png", "changed") for i in range(m.MAX_ROWS + 2)]
        body = m.comment_body(rows, url, "0" * 40, None, "https://run")
        self.assertEqual(m.MAX_ROWS, body.count("<br>changed"))
        self.assertIn("<summary>2 more</summary>", body)

    def test_no_difference_says_so(self):
        body = m.comment_body([], url, "0123456789abcdef", "fedcba9876543210", "https://run")
        self.assertIn("draws every preview PNG the same", body)
        self.assertNotIn("<img", body)


if __name__ == "__main__":
    unittest.main()
