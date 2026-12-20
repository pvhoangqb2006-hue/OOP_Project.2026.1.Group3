"""Launcher checks using only the Python standard library."""
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
import main


class LauncherTests(unittest.TestCase):
    def test_private_settings_and_export_precedence(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / ".env"
            path.write_text("# local\nDB_USER=local\nDB_PASSWORD='x=y #test'\nPATH=bad\n", encoding="utf8")
            env = {"DB_USER": "existing"}
            main.load_settings(env, path)
            self.assertEqual(env, {"DB_USER": "existing", "DB_PASSWORD": "x=y #test"})

    @patch("main.subprocess.run")
    @patch("main.current_service")
    def test_rebuild_then_reuse(self, health, run):
        health.side_effect = [None, "1.3.0", "1.3.0"]
        env = {"RECOMMENDATION_PORT": "18888"}
        main.connect_recommendation(env)
        main.connect_recommendation(env)
        run.assert_called_once()
        self.assertEqual(env["FASHION_RECOMMENDATION_PROVIDER"], "http")
        self.assertEqual(env["FASHION_RECOMMENDATION_URL"], "http://127.0.0.1:18888/v1/recommendations")
        self.assertIn(str(main.RECOMMENDATION / "compose.yaml"), run.call_args.args[0])
        self.assertEqual(run.call_args.kwargs["env"]["RECOMMENDATION_BUILD_ID"], health.call_args.args[1])

    @patch("main.subprocess.run")
    @patch("main.current_service")
    def test_external_service_and_explicit_rules(self, health, run):
        for env in [{"FASHION_RECOMMENDATION_URL": "http://other-host:8001/v1/recommendations"},
                    {"RECOMMENDATION_MANAGED": "false"}, {"FASHION_RECOMMENDATION_PROVIDER": "rules"}]:
            main.connect_recommendation(env)
        health.assert_not_called()
        run.assert_not_called()

    @patch("main.subprocess.run")
    @patch("main.current_service", return_value=None)
    def test_old_container_must_not_pass_after_update(self, health, run):
        with self.assertRaisesRegex(RuntimeError, "out of date"):
            main.connect_recommendation({})
        run.assert_called_once()


if __name__ == "__main__":
    unittest.main()
