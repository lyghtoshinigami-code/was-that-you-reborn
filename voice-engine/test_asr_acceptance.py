"""No microphone/model needed. Synthetic PCM and fake recognition replies only."""
import contextlib
import io
import json
import struct
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import wave
import benchmark_asr as bench


def wav(path, frames=3200, rate=16000, channels=1, width=2):
    with wave.open(str(path), 'wb') as f:
        f.setnchannels(channels)
        f.setsampwidth(width)
        f.setframerate(rate)
        f.writeframes(bytes(frames * channels * width))


class ASRAcceptance(unittest.TestCase):
    def test_bounds_and_format(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / 'sample.wav'
            for n in (3200, 96000):
                wav(p, n)
                self.assertEqual(len(bench.read_clip(p)), n*2)
            for options in ({'frames':3199}, {'frames':96001}, {'rate':48000},
                            {'channels':2}, {'width':1}):
                wav(p, **options)
                with self.assertRaises(ValueError):
                    bench.read_clip(p)

    def test_worker_errors_are_not_hidden_by_wer(self):
        groups = bench.summarize([('a','um dois'),('a','três quatro'),('a',''),('b','cinco')],
            [{'ok':True,'text':'um dois'}, {'ok':False,'text':''}, None, {'ok':True,'text':'seis'}])
        self.assertEqual(groups['a']['wer_percent'], 0)
        self.assertEqual(groups['a']['wer_including_failures_percent'], 50)
        self.assertEqual(groups['a']['coverage_percent'], 33.33)
        self.assertEqual(groups['a']['failed_silence_clips'], 1)
        self.assertEqual(groups['b']['wer_percent'], 100)

    def test_all_failed_or_silence_only(self):
        groups = bench.summarize([('a','um'),('b','')], [None,{'ok':True,'text':''}])
        self.assertIsNone(groups['a']['wer_percent'])
        self.assertEqual(groups['a']['wer_including_failures_percent'],100)
        self.assertIsNone(groups['b']['wer_percent'])
        self.assertEqual(groups['b']['false_speech'],0)

    def test_framing_alignment_disabled_and_report_has_no_transcript(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d); wav(root/'sample.wav')
            manifest=root/'manifest.csv'
            manifest.write_text('path,group,reference\nsample.wav,speaker_a,frase de teste\n',encoding='utf-8')
            reply=b'{"ok":true,"text":"frase de teste","reason":"ACCEPTED"}\n'
            for model in ('whisper-base','whisper-small','parakeet'):
                with patch('sys.argv',['benchmark_asr','--manifest',str(manifest),'--recognizer',model]), \
                     patch.object(bench.subprocess,'run',return_value=subprocess.CompletedProcess([],0,reply,b'')) as run, \
                     contextlib.redirect_stdout(io.StringIO()) as output:
                    bench.main()
                    payload=run.call_args.kwargs['input']
                    self.assertEqual(struct.unpack('>I',payload[:4])[0],6400)
                    self.assertEqual(len(payload),6404)
                    self.assertEqual(run.call_args.kwargs['env']['HF_HUB_OFFLINE'],'1')
                    self.assertNotIn('frase de teste',output.getvalue())
                    self.assertEqual(json.loads(output.getvalue())['groups']['speaker_a']['wer_percent'],0)

    def test_missing_worker_results_are_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d); wav(root/'sample.wav'); manifest=root/'manifest.csv'
            manifest.write_text('path,group,reference\nsample.wav,a,teste\n',encoding='utf-8')
            with patch('sys.argv',['benchmark_asr','--manifest',str(manifest),'--recognizer','whisper-base']), \
                 patch.object(bench.subprocess,'run',return_value=subprocess.CompletedProcess([],0,b'',b'')):
                with self.assertRaises(RuntimeError): bench.main()


if __name__ == '__main__':
    unittest.main()
