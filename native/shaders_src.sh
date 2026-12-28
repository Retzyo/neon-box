#!/usr/bin/env bash
# Compiles the Vulkan present shaders into shaders_spv.h (needs glslc from the NDK)
set -e; cd "$(dirname "$0")"; G=${GLSLC:-glslc}
{ echo "#pragma once"; echo "#include <cstdint>"
for s in vert frag; do $G -O --target-env=vulkan1.0 -mfmt=num -o /tmp/p.$s.inc shaders/present.$s; echo "static const uint32_t present_${s}_spv[] = {"; cat /tmp/p.$s.inc; echo "};"; done; } > shaders_spv.h
