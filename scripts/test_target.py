"""Exercise target isolation without touching the actual checkout or launching Gradle."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import target


class TargetTests(unittest.TestCase):
    def test_prepare_save_reapply_and_protect_edits(self):
        with TemporaryDirectory() as tmp, patch.object(target, "ROOT", Path(tmp)):
            root = Path(tmp)
            subprocess.run(["git", "init", "-q"], cwd=root, check=True)
            for name in target.INPUTS:
                if name in ("src", "gradle"):
                    (root / name).mkdir()
                else:
                    (root / name).write_text(name)
            (root / "scripts").mkdir()
            (root / "gradle.properties").write_text("minecraft_version=26.2\n")
            (root / "src/old").write_text("Old\n")
            project = root / "build/targets/26.3"
            port = root / "versions/26.3/port.patch"
            target.copy_inputs(root, project)
            (project / "src/old").unlink()
            (project / "src/new").write_text("Target\n")
            (project / "gradle.properties").write_text("minecraft_version=26.3\n")
            target.save("26.3", project, port)
            (project / "build").mkdir()
            (project / "build/cache").touch()
            (root / "src/shared").write_text("New shared code\n")
            target.prepare("26.3", project, port)
            self.assertTrue((project / "build/cache").exists())
            self.assertTrue((project / "src/shared").exists())
            self.assertTrue((root / "src/old").exists())
            self.assertFalse((project / "src/old").exists())
            self.assertFalse((root / "src/new").exists())
            self.assertEqual((project / "src/new").read_text(), "Target\n")
            (project / "src/new").write_text("Unsaved\n")
            with self.assertRaisesRegex(ValueError, "Unsaved"):
                target.prepare("26.3", project, port)
            self.assertEqual((project / "src/new").read_text(), "Unsaved\n")


if __name__ == "__main__":
    unittest.main()
