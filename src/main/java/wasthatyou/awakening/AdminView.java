package wasthatyou.awakening;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import wasthatyou.mind.foundation.SoundObserver;
import wasthatyou.mind.perception.ObservationInbox;
import wasthatyou.mind.tools.Capability;

/** A closed command vocabulary. No free-form query or disclosure of a world, subject or location. */
public enum AdminView {
    ON("on"), OFF("off"), STATUS("status"), KNOWLEDGE("knowledge"), TOOLS("tools"),
    REASONING("reasoning"), HISTORY("history"), PERFORMANCE("performance");

    public final String literal;
    AdminView(String literal) { this.literal = literal; }

    public List<String> apply(ObserverRuntime runtime) {
        if (this == ON) runtime.enable();
        if (this == OFF) runtime.disable();
        String status = "THE MIND · " + runtime.state() + " · geração " + runtime.generation()
            + " · somente observação" + (runtime.fault() == ObserverRuntime.Fault.NONE ? ""
                : " · suspensão por " + runtime.fault() + " · última leitura antes da suspensão");
        if (this == TOOLS) {
            var catalog = runtime.unavailable();
            String planned = catalog.stream().filter(key -> !key.equals(Capability.INVESTIGATE_SAMPLE.key))
                .map(Object::toString).collect(Collectors.joining(", "));
            return List.of(status,
                "Em operação quando ativo · som comum, memória e raciocínio em sombra · executores no jogo 0",
                "Somente simulação · " + Capability.INVESTIGATE_SAMPLE.key + " (indisponível no jogo).",
                "Planejadas e indisponíveis (" + (catalog.size() - 1) + ") · " + planned);
        }
        var summary = runtime.summary();
        if (summary == null) return List.of(status, "Sem amostras de uma sessão de observação.");
        var metrics = summary.knowledge();
        return switch (this) {
            case ON, OFF, STATUS -> List.of(status, "Ticks " + summary.ticks() + " · revisão " + metrics.revision()
                + " · avaliações " + summary.reviews() + " · intenções consideradas " + summary.intents()
                + " · ações enviadas 0");
            case KNOWLEDGE -> List.of(status,
                "Som comum · evidências admitidas " + metrics.evidence().admitted()
                + " · rejeitadas " + metrics.evidence().rejected() + " · fatos adquiridos " + metrics.accepted()
                + " · ativos " + metrics.live() + " · expirados " + metrics.expired(),
                "Duplicatas " + metrics.duplicates() + " · disputas " + metrics.disputed()
                + " · invalidações " + metrics.invalidated() + " · derivações " + metrics.derived()
                + " · retenção apenas em RAM");
            case REASONING, HISTORY -> {
                var history = runtime.history();
                var lines = new ArrayList<String>();
                lines.add(status);
                if (history.isEmpty()) lines.add("Sem avaliação de som comum nesta sessão.");
                if (this == HISTORY) lines.add("Retidas " + history.size() + "/" + SoundObserver.HISTORY
                    + " · sobrescritas " + (summary.reviews() - history.size()));
                int count = this == HISTORY ? 8 : 1;
                for (int i = Math.max(0, history.size() - count); i < history.size(); i++) {
                    var item = history.get(i);
                    String intention = item.considered() == 0 ? "sem premissa vigente"
                        : "investigar amostra local " + item.evidence() + " · captura " + item.captured()
                          + " · prazo " + item.deadline();
                    lines.add("Tick " + item.tick() + " · revisão " + item.revision() + " · sombra · " + intention
                        + " · candidatas " + item.considered() + " · adiadas " + item.deferred()
                        + " · aguardar · " + item.reason() + item.refusal().map(r -> " / " + r).orElse(""));
                }
                yield List.copyOf(lines);
            }
            case PERFORMANCE -> {
                var perf = runtime.performance();
                yield List.of(status,
                    "Janela " + perf.samples() + "/" + TickBudget.WINDOW + " ticks · janelas completas " + perf.windows()
                    + " · violações consecutivas " + perf.consecutiveBreaches() + "/" + TickBudget.MAX_BREACHES
                    + " · limites p95/p99 por componente 500/1000 µs",
                    timing("Núcleo", perf.core()), timing("Adaptador", perf.adapter()),
                    "Captura " + runtime.buffered() + "/" + SoundObserver.CAPTURE_LIMIT + " · pico " + runtime.capturePeak()
                    + " · descartes " + runtime.dropped() + " · fila " + summary.pending() + "/" + ObservationInbox.CAPACITY
                    + " · pico " + summary.peakQueue() + " · rejeições da fila " + metrics.evidence().rejected(),
                    "Memória " + metrics.occupied() + "/" + wasthatyou.mind.knowledge.Knowledge.Limits.DEFAULT.slots()
                    + " · pico " + metrics.peak() + " · variação na última janela completa " + runtime.lastGrowth()
                    + " · saturação " + metrics.saturation() + " · marcadores " + metrics.staleMarkers());
            }
            case TOOLS -> throw new AssertionError();
        };
    }

    private static String timing(String label, TickBudget.Timing t) {
        return label + " em ns · último " + t.last() + " · p50 " + t.p50() + " · p95 " + t.p95()
            + " · p99 " + t.p99() + " · pico da janela " + t.peak() + " · pico total " + t.lifetimePeak();
    }
}
