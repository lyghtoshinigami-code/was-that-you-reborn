package wasthatyou.mind.knowledge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import wasthatyou.mind.domain.Context;
import wasthatyou.mind.domain.LogicalClock;
import wasthatyou.mind.domain.Version;
import wasthatyou.mind.domain.Window;
import wasthatyou.mind.knowledge.Knowledge.Address;
import wasthatyou.mind.knowledge.Knowledge.Changes;
import wasthatyou.mind.knowledge.Knowledge.Entry;
import wasthatyou.mind.knowledge.Knowledge.Limits;
import wasthatyou.mind.perception.Evidence;
import wasthatyou.mind.perception.Observation.Claim;
import wasthatyou.mind.perception.Observation.Purpose;
import wasthatyou.mind.perception.Observation.Source;
import wasthatyou.mind.perception.ObservationInbox;

/** Single writer owned by MindSession. Its only evidence input is the bound admission queue. */
public final class SharedKnowledge {
    private static final int MAX_ALIASES = 8;
    private record Cause(Context context, Claim claim, long id) {}

    private record Retired(Purpose purpose, List<Cause> causes, boolean expired) {}

    /** A null assertion denotes withdrawal. A counter blocks both sides until the later expiry. */
    private record Slot(Purpose purpose, long end, Entry assertion, Evidence counter, List<Cause> causes) {
        boolean visible() { return assertion != null && counter == null; }
    }

    private final Context.Session scope;
    private final LogicalClock clock;
    private final ObservationInbox inbox;
    private final Limits limits;
    private final Map<Address, Slot> slots = new LinkedHashMap<>();
    private final Map<Cause, Address> causes = new HashMap<>();
    private final Map<Address, Retired> stale = new LinkedHashMap<>();
    private final Map<Cause, Address> retiredCauses = new HashMap<>();
    private final EnumMap<Source, Long> bySource = new EnumMap<>(Source.class);
    private Consolidation consolidation;
    private long priorRejections;
    private boolean incomplete, captureLoss;
    private long revision;
    private long lastTick = -1;
    private long accepted, duplicates, contradictions, expired, invalidated, derived, rejected, saturation, tooOld;
    private int peak, inspected, proposals;

    public SharedKnowledge(LogicalClock clock, ObservationInbox inbox, Limits limits) {
        this.scope = inbox.session();
        this.clock = Objects.requireNonNull(clock);
        this.inbox = Objects.requireNonNull(inbox);
        this.limits = Objects.requireNonNull(limits);
    }

    public void attachHistory(RegionalMemory archive) {
        clock.tick();
        if (revision != 0 || consolidation != null || limits.retentionTicks() != RegionalMemory.MAX_GAP)
            throw new IllegalStateException("History requires a fresh ordinary observation window");
        consolidation = new Consolidation(archive, scope);
    }

    public void markCaptureLoss() { clock.tick(); captureLoss = true; }
    public boolean incomplete() { return incomplete; }

    public boolean startTrial(Evidence basis, Episode.Strategy strategy, Episode.Forecast prediction,
                              Episode.Confidence confidence) {
        if (clock.tick() != lastTick || consolidation == null || incomplete || captureLoss || basis == null) return false;
        var slot = slots.get(Address.of(basis.report()));
        return slot != null && slot.visible() && slot.assertion().evidence().orElse(null) == basis
            && consolidation.begin(basis, strategy, prediction, confidence);
    }

    public long revision() { return revision; }

    /** One publication per tick. Stale commands fail before taking anything from the inbox. */
    public List<Evidence> advance(Changes changes) {
        if (changes.revision() != revision) throw new IllegalArgumentException("Obsolete revision");
        var batch = inbox.takeBatch();
        long tick = batch.tick();
        if (tick == lastTick) {
            if (changes.proposals().isEmpty() && changes.withdrawals().isEmpty()) return List.of();
            throw new IllegalStateException("Revision already published this tick");
        }
        if (tick < 0 || tick < lastTick) throw new IllegalStateException("Clock moved backwards");
        long next = Math.incrementExact(revision);
        inspected = 0;
        proposals = changes.proposals().size();
        if (consolidation != null) consolidation.advance(tick);
        long previousSaturation = saturation;
        long previousConflicts = contradictions;
        expire(tick);
        for (var evidence : batch.evidence()) admit(evidence, tick);
        // Withdrawal wins even when the first observation arrives in this very batch.
        for (var address : changes.withdrawals()) withdraw(address);
        pruneDescendants();
        derive(changes, tick);
        if (consolidation != null) {
            for (var evidence : batch.evidence()) {
                var slot = slots.get(Address.of(evidence.report()));
                if (slot != null && slot.visible() && slot.assertion().evidence().orElse(null) == evidence)
                    consolidation.observe(evidence);
            }
        }
        incomplete = captureLoss || priorRejections != inbox.rejections() || inbox.pending() != 0
            || previousSaturation != saturation || previousConflicts != contradictions;
        captureLoss = false;
        priorRejections = inbox.rejections();
        if (consolidation != null) consolidation.episodes().finishBatch(incomplete);
        peak = Math.max(peak, slots.size());
        lastTick = tick;
        revision = next;
        return batch.evidence();
    }

    private void derive(Changes changes, long tick) {
        if (changes.proposals().isEmpty()) return;
        var ordered = Inference.ordered(changes.proposals());
        if (ordered.isEmpty()) {
            rejected = add(rejected, proposals);
            return;
        }
        for (var proposal : ordered.get()) {
            var output = proposal.output();
            if (!output.context().session().equals(scope) || slots.containsKey(output)
                    || changes.withdrawals().contains(output)) {
                rejected = add(rejected, 1);
                continue;
            }
            var result = Inference.evaluate(proposal, tick, this::visible);
            if (result.isEmpty() || full()) {
                rejected = add(rejected, 1);
                continue;
            }
            var entry = result.get();
            slots.put(output, new Slot(entry.purpose(), entry.validity().end(), entry, null, List.of()));
            derived = add(derived, 1);
        }
    }

    private static long add(long counter, int delta) {
        return counter > Long.MAX_VALUE - delta ? Long.MAX_VALUE : counter + delta;
    }

    private boolean full() {
        if (slots.size() < limits.slots()) return false;
        saturation = add(saturation, 1);
        return true;
    }

    private void expire(long tick) {
        var it = slots.entrySet().iterator();
        while (it.hasNext()) {
            var pair = it.next();
            inspected++;
            var slot = pair.getValue();
            if (tick < slot.end()) continue;
            if (consolidation != null) consolidation.retire(pair.getKey());
            if (slot.assertion() != null) expired = add(expired, 1);
            if (limits.staleMarkers() > 0) {
                var key = pair.getKey();
                stale.put(key, new Retired(slot.purpose(), slot.causes(), slot.assertion() != null));
                for (var cause : slot.causes()) retiredCauses.put(cause, key);
                if (stale.size() > limits.staleMarkers()) {
                    var oldest = stale.keySet().iterator().next();
                    for (var cause : stale.remove(oldest).causes()) retiredCauses.remove(cause, oldest);
                }
            }
            for (var cause : slot.causes()) causes.remove(cause, pair.getKey());
            it.remove();
        }
    }

    private void withdraw(Address address) {
        var slot = slots.get(address);
        if (slot == null || slot.assertion() == null) return;
        slots.put(address, new Slot(slot.purpose(), slot.end(), null, null, slot.causes()));
        if (consolidation != null) consolidation.invalidate(address, false);
        invalidated = add(invalidated, 1);
    }

    private void admit(Evidence evidence, long tick) {
        var report = evidence.report();
        if (!scope.equals(evidence.context().session()) || !report.validity().contains(tick) || evidence.acquiredAt() != tick)
            throw new IllegalStateException("Mismatched admission boundary");
        var address = Address.of(report);
        var cause = new Cause(address.context(), address.claim(), report.cause());
        long horizon = add(address.observedAt(), limits.retentionTicks());
        long end = Math.min(horizon, report.validity().end());
        if (end <= tick) {
            tooOld = add(tooOld, 1);
            return;
        }
        if (stale.containsKey(address) || retiredCauses.containsKey(cause)) {
            duplicates = add(duplicates, 1);
            return;
        }
        var previous = report.cause() == 0 ? address : causes.getOrDefault(cause, address);
        var slot = slots.get(previous);
        if (slot != null) {
            // Keep aliases even when a different hook already supplied an ID.
            var ids = slot.causes();
            if (cause.id() != 0 && !ids.contains(cause)) {
                if (ids.size() < MAX_ALIASES) {
                    var updated = new ArrayList<>(ids);
                    updated.add(cause);
                    ids = List.copyOf(updated);
                    causes.put(cause, previous);
                } else {
                    saturation = add(saturation, 1);
                }
            }
            var prior = slot.visible() ? slot.assertion().evidence().orElseThrow().report() : null;
            boolean incompatible = prior != null && (!previous.cell().equals(address.cell())
                || prior.finding() != report.finding() || prior.ambience().changedFrom(report.ambience()));
            if (incompatible) {
                if (consolidation != null) consolidation.invalidate(previous, true);
                slots.put(previous, new Slot(slot.purpose(), Math.max(slot.end(), end),
                    slot.assertion(), evidence, ids));
                contradictions = add(contradictions, 1);
            } else {
                if (ids != slot.causes()) slots.put(previous,
                    new Slot(slot.purpose(), slot.end(), slot.assertion(), slot.counter(), ids));
                duplicates = add(duplicates, 1);
            }
            // A known causal alias must not hide a contradiction at its reported address.
            var exact = slots.get(address);
            if (!previous.equals(address) && exact != null && exact.visible()
                    && (exact.assertion().evidence().orElseThrow().report().finding() != report.finding()
                        || exact.assertion().evidence().orElseThrow().report().ambience().changedFrom(report.ambience()))) {
                if (consolidation != null) consolidation.invalidate(address, true);
                slots.put(address, new Slot(exact.purpose(), Math.max(exact.end(), end),
                    exact.assertion(), evidence, exact.causes()));
                contradictions = add(contradictions, 1);
            }
            return;
        }
        if (full()) return;
        var source = report.origin().source();
        var entry = new Entry(Version.V1, address, new Window(tick, end), evidence.confidence(),
            source.purpose, Set.of(source), Optional.of(evidence), List.of(), 0);
        if (report.cause() != 0) causes.put(cause, address);
        slots.put(address, new Slot(source.purpose, entry.validity().end(), entry, null,
            report.cause() == 0 ? List.of() : List.of(cause)));
        accepted = add(accepted, 1);
        bySource.put(source, add(bySource.getOrDefault(source, 0L), 1));
    }

    private Entry visible(Address address) {
        var slot = slots.get(address);
        return slot != null && slot.visible() ? slot.assertion() : null;
    }

    /** Parents always precede children in insertion order. One pass removes a whole invalid lineage. */
    private void pruneDescendants() {
        for (var pair : slots.entrySet()) {
            inspected++;
            var slot = pair.getValue();
            if (!slot.visible()) continue;
            for (var parent : slot.assertion().parents()) {
                if (visible(parent) == null) {
                    withdraw(pair.getKey());
                    break;
                }
            }
        }
    }

    public Memory.Operational reader(Context context, Purpose purpose) {
        clock.tick();
        Objects.requireNonNull(purpose);
        if (!context.session().equals(scope)) throw new IllegalArgumentException("Foreign session");
        return () -> project(context, purpose, clock.tick());
    }

    private Memory.Revision project(Context context, Purpose purpose, long tick) {
        var entries = new LinkedHashMap<Address, Entry>();
        var markers = new HashSet<Address>();
        stale.forEach((key, marker) -> {
            if (marker.expired() && context.equals(key.context()) && marker.purpose() == purpose) markers.add(key);
        });
        slots.forEach((key, slot) -> {
            if (!context.equals(key.context()) || slot.purpose() != purpose || !slot.visible()) return;
            if (tick >= slot.end()) markers.add(key);
            else entries.put(key, slot.assertion());
        });
        return new Memory.Revision(context, purpose, revision, tick, entries, markers);
    }

    public KnowledgeMetrics metrics() {
        clock.tick();
        int live = 0;
        int disputed = 0;
        for (var slot : slots.values()) {
            if (slot.visible()) live++;
            if (slot.counter() != null) disputed++;
        }
        return new KnowledgeMetrics(Version.V1, revision, lastTick, accepted, duplicates, contradictions,
            expired, invalidated, derived, rejected, saturation, tooOld, live, disputed, slots.size(), peak,
            causes.size() + retiredCauses.size(), stale.size(), inspected, proposals, bySource, inbox.totals());
    }

    public void clear() {
        if (consolidation != null) {
            consolidation.close();
            consolidation = null;
        }
        slots.clear();
        stale.clear();
        retiredCauses.clear();
        causes.clear();
        bySource.clear();
    }
}
