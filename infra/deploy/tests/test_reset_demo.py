"""見本のデータの作り直し。失敗したときに、前の中身のまま動き続けることを確かめる"""

import unittest

import test_transaction

import reset_demo
import state

from test_transaction import NEW


class FakeDemo:
    def __init__(self, server):
        self.server, self.data, self.kept, self.fails = server, "昨日", None, False

    def set_aside(self):
        self.kept, self.data = self.data, None

    def load(self):
        if self.fails:
            raise RuntimeError
        self.data = "今日"

    def put_back(self):
        if self.kept is not None:
            self.data, self.kept = self.kept, None

    def forget_kept(self):
        self.kept = None


class ResetDemoTest(test_transaction.TransactionTest):
    def setUp(self):
        super().setUp()
        self.demo = FakeDemo(self.server)

    def reset(self):
        return reset_demo.reset(self.app, self.server, self.demo)

    def test_new_data_is_served(self):
        self.assertEqual(self.reset(), 0)
        self.assertEqual((self.demo.data, self.demo.kept), ("今日", None))
        self.assertTrue(self.server.is_open and self.server.running)

    def test_failure_keeps_the_previous_data(self):
        self.demo.fails = True
        self.assertEqual(self.reset(), 1)
        self.assertEqual(self.demo.data, "昨日")
        self.assertTrue(self.server.is_open and self.server.running)

    def test_failure_before_setting_aside_keeps_the_data(self):
        self.server.broken = {"stop"}
        self.reset()
        self.assertEqual(self.demo.data, "昨日")

    def test_reset_waits_for_an_unfinished_release(self):
        state.begin(self.app.state, test_transaction.OLD, NEW)
        self.assertEqual(self.reset(), 1)
        self.assertEqual(self.demo.data, "昨日")
        self.assertNotIn("close", self.server.events)


# 継承したテストを、ここでもう一度動かさない
for name in [name for name in dir(test_transaction.TransactionTest) if name.startswith("test_")]:
    setattr(ResetDemoTest, name, None)

if __name__ == "__main__":
    unittest.main()
