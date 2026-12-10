"""Tests the scoring/transport boundary; replies are simulated, not model outputs."""
import io
import json
import unittest
from unittest.mock import Mock, patch
import benchmark_semantics as bench


def envelope(purpose, meaning, done=True):
    return io.BytesIO(json.dumps({'done':done,'response':json.dumps({'purpose':purpose,'meaning':meaning})}).encode())


class SemanticBenchmarkTests(unittest.TestCase):
    def test_unique_corpus(self):
        self.assertEqual(len(bench.CASES),19)
        self.assertEqual(len(bench.EXTENDED_CASES),103)
        self.assertEqual(len(set(c[0] for c in bench.EXTENDED_CASES)),103)
        self.assertTrue(all(c[1] in bench.PURPOSES for c in bench.EXTENDED_CASES))

    def test_scoring_and_transport_failures(self):
        cases=bench.CASES[:5]
        opener=Mock()
        opener.open.side_effect=[envelope('CALL','chamar'),envelope('QUESTION','pergunta'),
                                 TimeoutError(),envelope('QUESTION','',False),
                                 envelope('DISCOVERY','')]
        with patch.object(bench.urllib.request,'build_opener',return_value=opener):
            report=bench.run('test-model',cases)
        self.assertEqual(report['cases'],5)
        self.assertEqual(report['correct'],1)
        self.assertEqual(report['errors'],3)
        self.assertEqual(report['by_purpose']['QUESTION']['errors'],2)
        self.assertEqual(opener.open.call_count,5)
        self.assertEqual(opener.open.call_args.args[0].full_url,'http://127.0.0.1:11434/api/generate')

    def test_all_unavailable(self):
        opener=Mock();opener.open.side_effect=OSError('offline')
        with patch.object(bench.urllib.request,'build_opener',return_value=opener):
            report=bench.run('test-model',bench.CASES[:2])
        self.assertEqual(report['errors'],2)
        self.assertIsNone(report['median_ms'])
        self.assertIsNone(report['p95_ms'])


if __name__ == '__main__':
    unittest.main()
