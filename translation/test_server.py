import unittest
from unittest.mock import Mock, patch
import server


class TranslationTests(unittest.TestCase):
    def test_unauthorized_request_never_runs_inference(self):
        handler = Mock()
        handler.headers = {"X-Mundi-Service-Key": "wrong"}
        with patch.object(server, "SERVICE_KEY", "test-only-key-01234567890123456789"), patch.object(server, "translate") as translate:
            server.Handler.do_POST(handler)
            handler.reply.assert_called_once_with(401, {"error": "Unauthorized"})
            translate.assert_not_called()
            self.assertTrue(handler.close_connection)

    def setUp(self):
        server.translate.cache_clear()

    def test_chunks_preserve_all_words_without_truncation(self):
        tokenizer = Mock()
        tokenizer.encode.side_effect = lambda text, **kwargs: text.split()
        text = " ".join(f"word{i}" for i in range(1000))
        chunks = list(server.chunks(text, tokenizer))
        self.assertEqual(" ".join(chunks), text)
        self.assertTrue(all(len(chunk.split()) <= 180 for chunk in chunks))

    def test_rejects_changed_quantities(self):
        tokenizer, translator = Mock(), Mock()
        tokenizer.encode.return_value = ["tokens"]
        tokenizer.decode_pieces.return_value = "There are 30 students."
        translator.translate_batch.return_value = [Mock(hypotheses=[["tokens"]])]
        with patch.object(server, "model", return_value=(tokenizer, translator)):
            with self.assertRaisesRegex(ValueError, "numerical"):
                server.translate("Existem 20 alunos.", "pt-en")

    def test_keeps_literal_underscores_and_removes_sentencepiece_markers(self):
        tokenizer, translator = Mock(), Mock()
        tokenizer.encode.return_value = ["tokens"]
        tokenizer.decode_pieces.return_value = "▁Use the variable_a value 20."
        translator.translate_batch.return_value = [Mock(hypotheses=[["tokens"]])]
        with patch.object(server, "model", return_value=(tokenizer, translator)):
            result = server.translate("Use o valor variable_a 20.", "pt-en")
        self.assertEqual(result, "Use the variable_a value 20.")

    def test_exam_blanks_do_not_enter_model(self):
        tokenizer, translator = Mock(), Mock()
        tokenizer.encode.return_value = ["tokens"]
        tokenizer.decode_pieces.side_effect = ["Fill in", "and explain."]
        translator.translate_batch.return_value = [Mock(hypotheses=[["one"]]), Mock(hypotheses=[["two"]])]
        with patch.object(server, "model", return_value=(tokenizer, translator)):
            result = server.translate("Complete __________ e explique.", "pt-en")
        self.assertEqual(result, "Fill in __________ and explain.")
        for call in tokenizer.encode.call_args_list:
            self.assertNotIn("__________", call.args[0])


if __name__ == "__main__":
    unittest.main()
