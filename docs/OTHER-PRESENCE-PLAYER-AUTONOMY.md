# Player autonomy — native projects
The existing single cognition/controller remains authoritative. A project offers
one feasible dependency at a time; the body uses its normal navigation, recipe,
mining, farming and construction executors. Project attempts have cooldowns,
and urgent needs and visible iron are not replaced by leisure or farm work.
Native projects include equipment, shelter preparation, a local wheat plot,
bread and diamond tools. A visible diamond can be pursued once the body owns a
usable iron-tier pick. After full iron, the diamond project prepares supplies,
surveys and crafts the next diamond tool. All mining still requires perception,
tools, permissions and a real return path; no hidden-coordinate access.
Farming selects visible grass and nearby soil within water range, crafts a hoe
using actual recipes, consumes real seeds, and waits for vanilla crop growth.
Existing harvest/replant behavior is reused. The local plot ledger is runtime
only; crops themselves persist in the world. No automatic irrigation, animal
breeding, fishing, Nether or End progression, or complete player parity.
Full Java compilation and in-world milestones have not been verified for this
patch. Existing Qwen expedition advisor remains optional and iron-specific.

Shelter surveys now favor open flat terrain. Seed acquisition is only credited
after the existing drop collector releases the body and actual inventory count
has increased. Full diamond tools allow periodic autonomous survey projects.
Five policy regression tests were added; execution is pending.
