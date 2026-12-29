MATCHLOCK MUSKET — BLOCKBENCH MODEL, ANIMATIONS & AUDIO ASSETS
==============================================================

Note: Internal asset slugs (`sung_hoa_mai`) are preserved for compatibility with existing
GeckoLib geometry, animation, particle, and sound event identifiers.

1. CONTENTS
- sung_hoa_mai.bbmodel                : Blockbench project (167 cubes, 9 bones, 10 locators, 6 animations)
- sung_hoa_mai.geo.json               : Bedrock geometry (`geometry.sung_hoa_mai`)
- sung_hoa_mai.animation.json         : 6 Bedrock 1.8.0 animations with sound & particle keyframes
- sung_hoa_mai.png                    : 64x64 RGBA musket texture
- particles/                          : 7 Bedrock `.particle.json` definitions
- textures/particle/                  : 5 particle textures (smoke, flame, ember, powder, steam)
- sounds/                             : 10 `.wav` sound effects (converted to `.ogg` during GitHub Actions build)
- sung_hoa_mai_animations_preview.png : Animation overview preview
- sung_hoa_mai_fixes_closeup.png      : Close-up verification render

2. ANIMATIONS
1. animation.sung_hoa_mai.reload     (5.00s | once)               - Full black-powder reload & ramrod sequence
2. animation.sung_hoa_mai.shoot      (1.15s | once)               - Hipfire shot with pan flash & muzzle blast
3. animation.sung_hoa_mai.misfire    (0.90s | once)               - Rain / underwater wet-powder misfire
4. animation.sung_hoa_mai.aim        (0.40s | hold_on_last_frame) - Aim down sights (ADS)
5. animation.sung_hoa_mai.aim_shoot  (1.00s | hold_on_last_frame) - ADS firing recoil & recovery
6. animation.sung_hoa_mai.inspect    (4.40s | once)               - Detailed firearm inspection
