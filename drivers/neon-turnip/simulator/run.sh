#!/bin/sh
# run.sh <driver.so> : simulate it as an Adreno 650
rm -rf /tmp/mc; MESA_SHADER_CACHE_DIR=/tmp/mc timeout 270 qemu-aarch64 -L /usr/aarch64-linux-gnu ./sim "$1" v.spv f.spv ${2:-/tmp/ext.txt} 2>&1 | grep -v "simulator lacks\|/dev/ion"
