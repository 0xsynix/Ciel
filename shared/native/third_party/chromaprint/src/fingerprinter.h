// Copyright (C) 2016  Lukas Lalinsky
// Distributed under the MIT license, see the LICENSE file for details.

#ifndef CHROMAPRINT_FINGERPRINTER_H_
#define CHROMAPRINT_FINGERPRINTER_H_

#include <stdint.h>
#include <vector>
#include "audio_consumer.h"

namespace chromaprint {

class FFT;
class Chroma;
class ChromaNormalizer;
class ChromaFilter;
class AudioProcessor;
class FingerprintCalculator;
class FingerprinterConfiguration;
class SilenceRemover;

class Fingerprinter : public AudioConsumer
{
public:
	Fingerprinter(FingerprinterConfiguration *config = 0);
	~Fingerprinter();

	bool Start(int sample_rate, int num_channels);

	void Consume(const int16_t *input, int length);

	void Finish();

	const std::vector<uint32_t> &GetFingerprint() const;

	void ClearFingerprint();

	bool SetOption(const char *name, int value);

	const FingerprinterConfiguration *config() { return m_config; }

private:
	Chroma *m_chroma;
	ChromaNormalizer *m_chroma_normalizer;
	ChromaFilter *m_chroma_filter;
	FFT *m_fft;
	AudioProcessor *m_audio_processor;
	FingerprintCalculator *m_fingerprint_calculator;
	FingerprinterConfiguration *m_config;
	SilenceRemover *m_silence_remover;
};

};

#endif
