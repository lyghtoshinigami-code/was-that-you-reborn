package wasthatyou.awakening;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.EpisodicMemory;
import wasthatyou.mind.reasoning.NaturalContext;
import wasthatyou.mind.reasoning.Reflection;
import wasthatyou.mind.reasoning.ShadowPlanner;
import wasthatyou.mind.tools.Manifestation;

/** Deliberately omits cells, dimension names, save/session identifiers and all raw payloads. */
final class CognitiveReport {
    private CognitiveReport() {}

    static List<String> render(AdminView command, ObserverRuntime runtime, String status) {
        var lines = new ArrayList<String>();
        lines.add(status);
        var last = runtime.evaluation();
        if (command == AdminView.EPISODES || command == AdminView.LEARNING || command == AdminView.REFLECTION) {
            var records = runtime.episodes();
            if (command == AdminView.EPISODES) {
                lines.add("Experiências em sombra " + records.size() + "/" + EpisodicMemory.CAPACITY
                    + " · teste pendente " + (runtime.testing() ? "sim" : "não"));
                for (int i = Math.max(0, records.size() - 6); i < records.size(); i++)
                    lines.add(episode(records.get(i)));
            } else if (command == AdminView.LEARNING) {
                lines.add("Previsões por estratégia · apenas episódios retidos · sem efeito em atributos");
                Reflection.summarize(records).forEach((strategy, result) -> lines.add(strategy
                    + " · confirmadas " + result.supported() + " · refutadas " + result.refuted()
                    + " · inconclusivas " + result.inconclusive()));
                if (records.isEmpty()) lines.add("Ainda sem resultados.");
                last.ifPresent(frame -> {
                    var prior = frame.context().prior();
                    lines.add("Base da última avaliação comparável · mesma região " + prior.same()
                        + " · outra " + prior.different() + " · inconclusivas " + prior.inconclusive());
                });
            } else {
                last.ifPresent(frame -> {
                    lines.add("Última escolha " + frame.selected().strategy() + " · motivo " + frame.selected().reason()
                        + " · evidência local " + frame.selected().evidence() + " · revisão " + frame.revision());
                    lines.add("Alternativas descartadas · " + discarded(frame));
                });
                if (records.isEmpty()) lines.add("Nenhum episódio encerrado.");
                else {
                    var item = records.getLast();
                    lines.add("Último episódio encerrado · " + episode(item));
                    runtime.lastExperiment().ifPresent(origin -> {
                        lines.add("Intenção de origem " + origin.selected().strategy() + " · " + origin.selected().reason()
                            + " · evidência local " + origin.selected().evidence() + " · revisão " + origin.revision());
                        lines.add("Descarte na origem · " + discarded(origin));
                    });
                    lines.add("Interpretação " + item.belief() + " · revisão sugerida " + Reflection.review(item));
                }
            }
            return List.copyOf(lines);
        }
        if (command == AdminView.MOTIVATIONS)
            lines.add("Sem fonte ligada · " + java.util.Arrays.stream(NaturalContext.Facet.values())
                .filter(facet -> !facet.supported).map(Enum::name).collect(Collectors.joining(", ")));
        if (last.isEmpty()) {
            lines.add("Sem avaliação nesta geração. Aguardando percepção admissível.");
            return List.copyOf(lines);
        }
        var frame = last.orElseThrow();
        lines.add("Sombra · tick " + frame.tick() + " · revisão " + frame.revision()
            + " · contexto " + frame.context().signals().stream().sorted().toList());
        switch (command) {
            case MOTIVATIONS -> {
                for (var choice : frame.alternatives()) {
                    var option = choice.intention();
                    lines.add(option.motive() + " · " + option.priority() + " · " + option.reason());
                }
            }
            case INTENTIONS -> {
                for (var choice : frame.alternatives()) {
                    var option = choice.intention();
                    lines.add(option.strategy() + " · " + option.motive() + " · " + option.confidence()
                        + " · evidência " + option.evidence() + " · prazo " + option.deadline());
                }
                lines.add("Requisitos da escolha " + frame.selected().requirements());
            }
            case PLANNING -> {
                var selected = frame.selected();
                lines.add("Preferência cognitiva " + selected.strategy() + " · " + selected.reason()
                    + " · previsão " + frame.forecast().map(Enum::name).orElse("nenhuma nova"));
                runtime.currentExperiment().ifPresent(origin ->
                    lines.add("Teste em curso · " + origin.selected().strategy() + " · " + origin.forecast().orElseThrow()
                        + " · prazo local " + origin.selected().deadline()));
                lines.add("Conclusão " + selected.completion() + " · encerramento " + selected.abandonment());
                lines.add("Alternativas · " + discarded(frame));
                lines.add("Forma considerada " + selected.consideredForm() + " · limite "
                    + selected.consideredForm().limit + " · forma empregada pelo núcleo " + Manifestation.ABSENT);
                for (var contract : runtime.requirements(selected.consideredForm()))
                    lines.add(contract.capability() + (contract.available() ? " · disponível" : " · indisponível")
                        + " · requisitos " + contract.requirements().stream().sorted().toList());
                lines.add("Execução · aguardar · " + frame.executionGate()
                    + " · ordens enviadas 0 · ações do legado sem telemetria");
            }
            default -> throw new IllegalArgumentException("Not a cognitive report");
        }
        return List.copyOf(lines);
    }

    private static String discarded(ShadowPlanner.Evaluation frame) {
        return frame.alternatives().stream().filter(a -> a.disposition() != ShadowPlanner.Disposition.SELECTED)
            .map(a -> a.intention().strategy() + " " + a.disposition()).collect(Collectors.joining(", "));
    }

    private static String episode(Episode item) {
        return "Tick lógico " + item.opened() + "–" + item.closed() + " · " + item.strategy()
            + " · premissa " + item.premise() + " · " + item.ambience().cycle() + "/" + item.ambience().sky()
            + " · suporte " + item.confidence() + " · previsão " + item.expected()
            + " · observação " + item.observed() + " · " + item.verdict();
    }
}
