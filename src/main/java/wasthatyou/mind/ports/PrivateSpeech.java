package wasthatyou.mind.ports;

import java.util.Optional;
import wasthatyou.mind.domain.Version;

/**
 * Boundary for private adapters only. Inputs, outputs and consent checks stay on the
 * private side. No audio, text, private job token or provider passes through MindSession.
 */
public interface PrivateSpeech {
    Version version();

    interface Job<I, O> extends PrivateSpeech {
        boolean tryStart(I authorizedInput);
        Optional<O> poll();
        void revoke();
    }

    interface Recognizer<Clip, Transcript> extends Job<Clip, Transcript> {}
    interface Synthesizer<Expression, Clip> extends Job<Expression, Clip> {}
    interface Interpreter<Expression, Category> extends Job<Expression, Category> {}
}
