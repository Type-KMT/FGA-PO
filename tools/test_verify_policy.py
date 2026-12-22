"""Synthetic security-check cases, never a real APK or account."""
from pathlib import Path
import struct
import tempfile
import unittest
from zipfile import ZipFile
import xml.etree.ElementTree as ET

from verify_ci_policy import validate_manifest, validate_workflows, locked_uses
from verify_release_apk import has_signing_block


class PolicyTests(unittest.TestCase):
    def manifest(self, body):
        return ET.fromstring('<manifest xmlns:android="http://schemas.android.com/apk/res/android">' +
                             body + '</manifest>')

    def test_reject_internet(self):
        with self.assertRaisesRegex(ValueError, "Forbidden permission"):
            validate_manifest(self.manifest('<uses-permission android:name="android.permission.INTERNET"/>'))

    def test_reject_vpn_permission_not_only_uses(self):
        with self.assertRaisesRegex(ValueError, "Forbidden permission"):
            validate_manifest(self.manifest('<application><service android:permission="android.permission.BIND_VPN_SERVICE"/></application>'))

    def test_existing_media_projection_is_allowed(self):
        validate_manifest(self.manifest('<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"/>'))

    def test_current_lock_alignment(self):
        validate_workflows()

    def test_action_subpath_case(self):
        self.assertEqual(locked_uses("      - uses: Actions/Checkout@v7.0.1\n"
                                     "      - uses: gradle/actions/setup-gradle@v6.5.0\n"),
                         {"actions/checkout@v7.0.1", "gradle/actions@v6.5.0"})

    def test_signing_block_magic(self):
        with tempfile.TemporaryDirectory() as d:
            apk = Path(d, "sample.apk")
            with ZipFile(apk, "w") as z:
                z.writestr("AndroidManifest.xml", "synthetic")
            self.assertFalse(has_signing_block(apk))
            data = bytearray(apk.read_bytes())
            eocd = data.rfind(b"PK\x05\x06")
            directory = struct.unpack_from("<I", data, eocd + 16)[0]
            magic = b"APK Sig Block 42"
            data[directory:directory] = magic
            struct.pack_into("<I", data, eocd + len(magic) + 16, directory + len(magic))
            apk.write_bytes(data)
            self.assertTrue(has_signing_block(apk))


if __name__ == "__main__":
    unittest.main()
