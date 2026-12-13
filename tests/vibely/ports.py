import sys
import unittest
from pathlib import Path

sys.path.insert(0,str(Path(__file__).resolve().parents[2]/"scripts"))
from vibely import loopback_only

class PortTests(unittest.TestCase):
    def test_local_stack(self):
        self.assertTrue(loopback_only([{"5432/tcp":[{"HostIp":"127.0.0.1"},{"HostIp":"::1"}]},{"5000/tcp":None}]))
    def test_docker_desktop_wildcards(self):
        for addr in ["0.0.0.0","::","192.168.1.2"]:
            self.assertFalse(loopback_only([{"5432/tcp":[{"HostIp":"127.0.0.1"},{"HostIp":addr}]}]))
    def test_missing_bindings(self):
        self.assertFalse(loopback_only([]))
        self.assertFalse(loopback_only([{"8025/tcp":None}]))

if __name__=="__main__":
    unittest.main()
