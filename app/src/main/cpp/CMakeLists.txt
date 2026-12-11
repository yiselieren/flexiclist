cmake_minimum_required(VERSION 3.22.1)
project(flexiclist_speech LANGUAGES C CXX)

set(SPEECH_SOURCES "${CMAKE_CURRENT_SOURCE_DIR}/../../../build/speech/sources")
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "Build static speech dependencies" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "Use the Android ABI baseline" FORCE)
set(GGML_AVX OFF CACHE BOOL "Use the Android ABI baseline" FORCE)
set(GGML_AVX2 OFF CACHE BOOL "Use the Android ABI baseline" FORCE)
set(GGML_F16C OFF CACHE BOOL "Use the Android ABI baseline" FORCE)
set(GGML_FMA OFF CACHE BOOL "Use the Android ABI baseline" FORCE)
set(GGML_BMI2 OFF CACHE BOOL "Use the Android ABI baseline" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "Use the ggml thread pool" FORCE)
set(GGML_ACCELERATE OFF CACHE BOOL "Build without Apple Accelerate" FORCE)
set(WHISPER_ALL_WARNINGS OFF CACHE BOOL "Silence third-party warnings" FORCE)
add_subdirectory("${SPEECH_SOURCES}/whisper.cpp-1.8.3" whisper)
foreach(target whisper ggml ggml-base ggml-cpu)
    target_compile_options(${target} PRIVATE -O3)
endforeach()

set(FLITE "${SPEECH_SOURCES}/flite-2.2")
file(GLOB FLITE_SOURCES
    "${FLITE}/src/cg/*.c" "${FLITE}/src/hrg/*.c" "${FLITE}/src/lexicon/*.c"
    "${FLITE}/src/regex/*.c" "${FLITE}/src/speech/*.c" "${FLITE}/src/stats/*.c"
    "${FLITE}/src/synth/*.c" "${FLITE}/src/utils/*.c" "${FLITE}/src/wavesynth/*.c"
    "${FLITE}/lang/usenglish/*.c" "${FLITE}/lang/cmulex/*.c" "${FLITE}/lang/cmu_us_slt/*.c")
list(FILTER FLITE_SOURCES EXCLUDE REGEX "cst_(file_(palmos|wince)|mmap_(none|win32))\\.c$")
# These tables are included by the Flite source files that use them.
list(FILTER FLITE_SOURCES EXCLUDE REGEX "cmu_lex_(data_raw|num_bytes|phones_huff_table|entries_huff_table)\\.c$")
add_library(flite STATIC ${FLITE_SOURCES}
    "${FLITE}/src/audio/audio.c" "${FLITE}/src/audio/au_streaming.c"
    "${FLITE}/src/audio/au_none.c" "${FLITE}/src/audio/auclient.c")
target_include_directories(flite PUBLIC "${FLITE}/include"
    PRIVATE "${FLITE}/lang/usenglish" "${FLITE}/lang/cmulex")
target_compile_definitions(flite PRIVATE CST_NO_SOCKETS)
target_compile_options(flite PRIVATE -O2)

add_library(flexiclist_speech SHARED offline_speech.cpp)
target_compile_features(flexiclist_speech PRIVATE cxx_std_17)
target_link_libraries(flexiclist_speech PRIVATE whisper flite log)
