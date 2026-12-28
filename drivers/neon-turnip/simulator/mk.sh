# msm_kgsl.h is src/freedreno/vulkan/msm_kgsl.h of Mesa; libz.so here is zlib built for arm64 Linux
aarch64-linux-gnu-gcc -O1 -g -w -rdynamic -D__user= -I. -I../stable/include sim.c -o sim -Wl,--no-as-needed -L. -lz -ldl -lpthread -lm -Wl,-rpath,'$ORIGIN'
