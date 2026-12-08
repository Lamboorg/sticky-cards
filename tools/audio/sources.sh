#!/usr/bin/env bash
# Downloads the recording sources used by build_audio.py.
set -euo pipefail
git clone -q --depth 1 https://github.com/tofugu/japanese-vocabulary-pronunciation-audio.git /tmp/tofugu
curl -fsSL --retry 3 -o /tmp/ka.zip https://media.kanjialive.com/examples_audio/audio-opus.zip
mkdir -p /tmp/ka && unzip -q -o /tmp/ka.zip -d /tmp/ka
dirname "$(find /tmp/ka -name '*.opus' | head -1)" > /tmp/ka_dir
echo "Kanji alive files: $(ls "$(cat /tmp/ka_dir)" | wc -l)"
curl -fsSL --retry 3 -o /tmp/ka_data.csv https://raw.githubusercontent.com/kanjialive/kanji-data-media/master/language-data/ka_data.csv
