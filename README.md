# ApexRidge — Open-World Bike Racing (OpenGL ES 3.0)

Native Android (Kotlin) open-world bike racing game built for **Termux + GitHub Actions** with zero bloated engine runtime (APK well under 50 MB).

## Included Graphics & Gameplay Tech
- **Perlin Noise Terrain** (`world/PerlinNoise.kt`) — 5-octave fBM heightmap + carved lake basin
- **Catmull-Rom Spline Road** (`world/SplineRoad.kt`) — Draped closed-loop highway with banking & curb UVs
- **4-Layer Splat Mapping** (`world/TerrainMesh.kt`) — Height & slope shader blending sand, grass, dirt, and cliff rock
- **Animated GLSL Water Shader** (`world/WaterMesh.kt`) — Multi-wave displacement, Fresnel reflections, foam & solar glint
- **GPU Instancing** (`world/InstancedWorldProps.kt`) — `glDrawElementsInstanced` for 320 pine trees, 200 rocks & spline neon poles
- **Procedural PBR Texture Mapping** (`engine/ProceduralTextures.kt`) — Runtime seamless textures + mipmaps
- **High-Poly Procedural Sportbike** (`bike/BikeMesh.kt`) — Spinning torus tires, rims, fairings, dual exhausts & glowing LEDs
- **Analytic 2-Bone Rider IK** (`bike/RiderIK.kt`) — Hands locked to steering handlebars & feet locked to footpegs while leaning
- **Horizontal Glass UI Controls** (`res/layout/activity_main.xml`) — Steer, Gas, Brake, Nitro, Camera & Road Reset

## Termux -> GitHub APK Build
```bash
termux-setup-storage
cd ~
unzip ~/storage/downloads/ApexRidge.zip -d ApexRidge
cd ApexRidge
git init
git add .
git commit -m "Initial ApexRidge open-world game"
git remote add origin https://github.com/<USERNAME>/<REPO>.git
git push -u origin master
```
Open your repo on GitHub -> **Actions** tab -> download **ApexRidge-APK**!
