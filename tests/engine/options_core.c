/* A core that is only a list of options, in English and in the language it is asked for. One text of each kind has no translation. Its state is the number of pictures it drew. */
#include <stdio.h>
#include <string.h>
#include "libretro.h"
static retro_environment_t env; static retro_video_refresh_t video; static uint16_t px[16]; static int drawn;
static struct retro_core_option_v2_category cats_us[] = {{"sys", "System", "About the console"}, {"pic", "Picture", 0}, {0}}, cats_it[] = {{"sys", "Sistema", 0}, {0}};
static struct retro_core_option_v2_definition us[] = {{"t_region", "System > Region", "Region", "Where it was sold", 0, "sys", {{"auto", "Automatic"}, {"50", "50 Hz"}, {0}}, "auto"}, {"t_filter", "Filter", 0, "Softer picture", 0, "pic", {{"off", "Off"}, {"on", "On"}, {0}}, "off"}, {0}};
/* another order, no label for one value, no text for the second option */
static struct retro_core_option_v2_definition it[] = {{"t_filter", 0, 0, 0, 0, 0, {{0}}, 0}, {"t_region", "Sistema > Regione", "Regione", "Dove era in vendita", 0, 0, {{"50", 0}, {"auto", "Automatica"}, {0}}, 0}, {0}};
static struct retro_core_option_definition us1[] = {{"o_speed", "Speed", "How fast", {{"1", "Normal"}, {"2", "Double"}, {0}}, "1"}, {0}}, it1[] = {{"o_speed", "Velocità", 0, {{"2", "Doppia"}, {0}}, 0}, {0}};
void retro_set_environment(retro_environment_t e) { env = e; unsigned lang = 0; bool no = true; env(RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME, &no); env(RETRO_ENVIRONMENT_GET_LANGUAGE, &lang);
  static struct retro_core_options_v2 a, b; a.categories = cats_us; a.definitions = us; b.categories = cats_it; b.definitions = it; struct retro_core_options_v2_intl i = {&a, lang == RETRO_LANGUAGE_ITALIAN ? &b : 0}; env(RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL, &i);
  struct retro_core_options_intl j = {us1, lang == RETRO_LANGUAGE_ITALIAN ? it1 : 0}; env(RETRO_ENVIRONMENT_SET_CORE_OPTIONS_INTL, &j); }
void retro_set_video_refresh(retro_video_refresh_t v) { video = v; } void retro_set_audio_sample(retro_audio_sample_t a) {} void retro_set_audio_sample_batch(retro_audio_sample_batch_t a) {} void retro_set_input_poll(retro_input_poll_t p) {} void retro_set_input_state(retro_input_state_t s) {}
void retro_init(void) {} void retro_deinit(void) {} unsigned retro_api_version(void) { return RETRO_API_VERSION; } void retro_get_system_info(struct retro_system_info* i) { memset(i, 0, sizeof *i); i->library_name = "options"; i->library_version = "1"; i->valid_extensions = "bin"; i->need_fullpath = true; }
void retro_get_system_av_info(struct retro_system_av_info* i) { memset(i, 0, sizeof *i); i->geometry.base_width = i->geometry.max_width = i->geometry.base_height = i->geometry.max_height = 4; i->timing.fps = 60; i->timing.sample_rate = 32000; }
void retro_set_controller_port_device(unsigned p, unsigned d) {} void retro_reset(void) {} void retro_run(void) { drawn++; video(px, 4, 4, 8); } size_t retro_serialize_size(void) { return sizeof drawn; } bool retro_serialize(void* d, size_t n) { memcpy(d, &drawn, sizeof drawn); return true; } bool retro_unserialize(const void* d, size_t n) { memcpy(&drawn, d, sizeof drawn); return true; }
void retro_cheat_reset(void) {} void retro_cheat_set(unsigned i, bool e, const char* c) {} bool retro_load_game(const struct retro_game_info* g) { return true; } bool retro_load_game_special(unsigned t, const struct retro_game_info* g, size_t n) { return false; } void retro_unload_game(void) {} unsigned retro_get_region(void) { return 0; } void* retro_get_memory_data(unsigned i) { return 0; } size_t retro_get_memory_size(unsigned i) { return 0; }
