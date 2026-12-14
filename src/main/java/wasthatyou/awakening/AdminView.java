package wasthatyou.awakening;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import wasthatyou.mind.foundation.SoundObserver;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.perception.ObservationInbox;
import wasthatyou.mind.tools.Capability;

/** A closed command vocabulary. No free-form query or disclosure of a world, subject or location. */
public enum AdminView {
    ON("on"), OFF("off"), STATUS("status"), KNOWLEDGE("knowledge"), TOOLS("tools"),
    REASONING("reasoning"), HISTORY("history"), PERFORMANCE("performance"),
    MEMORY("memory"), PERSISTENCE("persistence"), EVOLUTION("evolution"),
    MOTIVATIONS("motivations"), INTENTIONS("intentions"), PLANNING("planning"),
    EPISODES("episodes"), LEARNING("learning"), REFLECTION("reflection");

    public final String literal;
    AdminView(String literal) { this.literal = literal; }

    public List<String> apply(ObserverRuntime runtime) {
        if (this == ON) runtime.enable();
        if (this == OFF) runtime.disable();
        String status = "THE MIND · " + runtime.state() + " · geração " + runtime.generation()
            + " · somente observação" + (runtime.fault() == ObserverRuntime.Fault.NONE ? ""
                : " · suspensão por " + runtime.fault() + " · última leitura antes da suspensão");
        switch (this) {
            case MOTIVATIONS, INTENTIONS, PLANNING, EPISODES, LEARNING, REFLECTION -> {
                return CognitiveReport.render(this, runtime, status);
            }
            default -> { }
        }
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
        if (this == PERSISTENCE) {
            var store = runtime.storageStatus();
            if (store == null) return List.of(status, "Apenas RAM · sem armazenamento conectado");
            return List.of(status, "Armazenamento " + store.state() + " · escritor 1.1 · política " + RegionalMemory.POLICY
                + " · bytes verificados " + store.bytes() + "/1048576",
                "Revisão confirmada " + (store.committed() == null ? "nenhuma" : store.committed().tick())
                + " · gravações verificadas " + store.saves() + " · origem "
                + (store.restored() ? "restaurada" : store.committed() != null ? "nova" : "indisponível"),
                "Leitura em ns " + store.readNanos() + " · última gravação " + store.lastWriteNanos()
                + " · pico de gravação " + store.peakWriteNanos());
        }
        if (this == MEMORY || this == EVOLUTION) {
            var counts = runtime.counts();
            String working = "Operacional · fatos adquiridos nesta geração "
                + (summary == null ? 0 : summary.knowledge().accepted())
                + " · vigentes " + (summary == null ? 0 : summary.knowledge().live());
            String historical = counts == null ? "Sem histórico disponível"
                : "Histórico regional · restaurados na abertura " + counts.restored()
                + " · promoções nesta abertura " + counts.newPromotions() + " · com suporte " + counts.active()
                + " · ocupação " + counts.occupied() + "/" + RegionalMemory.CAPACITY
                + " · tick lógico " + counts.ticks();
            if (this == MEMORY) return List.of(status, working, historical,
                "Episódica · " + runtime.episodes().size() + " encerrados · semântica reservada");
            if (counts == null) return List.of(status, working, historical);
            var totals = counts.totals();
            return List.of(status, working, historical,
                "Acumulado · promoções " + totals.promoted() + " · reconfirmações " + totals.reinforced()
                + " · invalidações " + totals.invalidated() + " · por conflito " + totals.disputed()
                + " · por retirada " + totals.withdrawn(),
                "Registros removidos · validade " + totals.expired() + " · capacidade " + totals.evicted());
        }
        if (runtime.state() == ObserverRuntime.State.STARTING)
            return List.of(status, "Aguardando a verificação do armazenamento.");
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
                + " · fatos operacionais em RAM");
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
                var peak = runtime.peak();
                yield List.of(status,
                    "Janela " + perf.samples() + "/" + TickBudget.WINDOW + " ticks · janelas completas " + perf.windows()
                    + " · violações consecutivas " + perf.consecutiveBreaches() + "/" + TickBudget.MAX_BREACHES
                    + " · limites p95/p99 por componente 500/1000 µs",
                    timing("Núcleo", perf.core()), timing("Adaptador", perf.adapter()),
                    "Pico do núcleo · tick " + peak.tick() + " · entradas " + peak.samples()
                    + " · fila após admissão " + peak.pending() + " · avaliação " + (peak.reviewed() ? "sim" : "não"),
                    "Captura " + runtime.buffered() + "/" + SoundObserver.CAPTURE_LIMIT + " · pico " + runtime.capturePeak()
                    + " · descartes " + runtime.dropped() + " · fila " + summary.pending() + "/" + ObservationInbox.CAPACITY
                    + " · pico " + summary.peakQueue() + " · rejeições da fila " + metrics.evidence().rejected(),
                    "Memória " + metrics.occupied() + "/" + wasthatyou.mind.knowledge.Knowledge.Limits.DEFAULT.slots()
                    + " · pico " + metrics.peak() + " · variação na última janela completa " + runtime.lastGrowth()
                    + " · saturação " + metrics.saturation() + " · marcadores " + metrics.staleMarkers());
            }
            case TOOLS, MEMORY, PERSISTENCE, EVOLUTION, MOTIVATIONS, INTENTIONS, PLANNING, EPISODES, LEARNING, REFLECTION -> throw new AssertionError();
        };
    }

    private static String timing(String label, TickBudget.Timing t) {
        return label + " em ns · último " + t.last() + " · p50 " + t.p50() + " · p95 " + t.p95()
            + " · p99 " + t.p99() + " · pico da janela " + t.peak() + " · pico total " + t.lifetimePeak();
    }
}
