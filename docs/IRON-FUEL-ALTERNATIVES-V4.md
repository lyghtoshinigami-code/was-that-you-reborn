# Iron fuel alternatives v4
Evidence: new-world inventory after two hours still has stone pickaxe, two torches, portable table/furnace and no visible iron or coal. The new session log has not been provided; no claim is made about the actual selected task or precise failure.
- Add a real, bounded visible-coal mining objective, independent of iron expedition movement. The existing physical mining and pickup executors remain authoritative.
- Resolve torch and fuel dependencies via observable coal before charcoal where appropriate.
- During repeated charcoal/placement cooldowns, survey for exposed coal/iron rather than only retrying the station. Keep the actual dependency chain.
- Recognize visible exposed iron from a lit sky-exposed position without requiring sky directly above the solid ore.
- Runtime identifier: policy=iron-fuel-v4.
- Added regression cases for the screenshot inventory. Gradle and in-world tests not executed in this environment.
