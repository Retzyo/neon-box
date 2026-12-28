# Neon Turnip

Mesa's Vulkan driver for Adreno GPUs, for the Snapdragon 865 (`-march=armv8.2-a+fp16+dotprod -mtune=cortex-a77`), kernel interface KGSL.

| File | What | In the app |
| --- | --- | --- |
| `neon-turnip.zip` | r2: Mesa 26.3.2 + `neon-r2.patch` | used by itself on an Adreno 650 |
| `neon-turnip-test.zip` | r3: Mesa 26.3.3 + `neon-r3.patch` | only in the list, for the person to choose: it has not run on a real phone |

`neon-r3.patch` is everything on top of 26.3.3: the changes of r2 and seven commits of Mesa's main branch (MIT, their authors are in Mesa's history):

- `df4ac9017` ir3: separate dominance stacks (less work while compiling, same result)
- `fa252c1c9`, `6259aefcc` 32-bit division: right also when the GPU's reciprocal is one step too high
- `1c87c6018` tu: wait before registers that were just written are read
- `15d4459ec` tu/a6xx: a GPU hang when stencil is switched on and off (QCTDD05884411)
- `29ddd5a98` ir3: a missing wait on the first three a6xx generations (QCTDD04741152)
- `07f3b0b45` tu/a6xx: at most 16 combined image samplers are loaded ahead

Build of r3: Android NDK r29, `cross-r3.txt` with the path of the NDK filled in, then `meson setup b --wrap-mode=nofallback
--cross-file cross-r3.txt -Dbuildtype=release -Dplatforms=android -Dplatform-sdk-version=33 -Dandroid-stub=true
-Dgallium-drivers= -Dvulkan-drivers=freedreno -Dfreedreno-kmds=kgsl -Degl=disabled -Dopengl=false -Dvideo-codecs=
-Dzstd=disabled -Dllvm=disabled`, `ninja -C b src/freedreno/vulkan/libvulkan_freedreno.so`, `llvm-strip --strip-unneeded`.
r2 was made without the NDK: `cross.txt`, `mkstub.py` (link-time stubs from bionic's symbol lists) and `tc.cmake` (libc++ and compiler-rt).

`simulator/` loads the Android binary on a PC (qemu-aarch64) and answers for the kernel as an Adreno 650: it creates the device,
compiles 160 pipelines on four threads and records and submits 300 frames. It draws nothing: it can't show rendering mistakes.

- `FAULT=100` makes the simulated GPU hang on submit 100, `QUERY=1` reads queries that never end (256, or `QN` of them), and `FLAGS=sysmem` with
  `TU_DEBUG_FILE` switches the render mode while running. Plain 26.3.2 loses the device in the first and fails the second; r2 and r3 pass.
- `mkcorpus.py HOST_SHADERS OUT` makes a set of compute shaders, `CORPUS=OUT/list` compiles them and prints time and instruction counts;
  `PLAIN=1` leaves the counts out, so that the shader cache can be measured (`MESA_SHADER_CACHE_DISABLE=false`, run it twice).
