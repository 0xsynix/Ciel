#include "arm_math.h"

namespace signalsmith { namespace linear {

namespace _impl {
}

template<>
struct Pow2FFT<float> {
	static constexpr bool prefersSplit = false;

	using Complex = std::complex<float>;

	Pow2FFT(size_t size=0) {
		resize(size);
	}
	~Pow2FFT() {
		if (simpleFFT) delete simpleFFT;
	}
	Pow2FFT(const Pow2FFT &other) = delete;
	Pow2FFT(Pow2FFT &&other) : instance(other.instance), simpleFFT(other.simpleFFT), tmp(std::move(other.tmp)) {
		other.simpleFFT = nullptr;
	}

	void resize(size_t size) {
		if (simpleFFT) delete simpleFFT;
		simpleFFT = nullptr;

		if (size >= minSize && size <= maxSize) {
			arm_cfft_init_f32(&instance, uint16_t(size));
			tmp.resize(size);
		} else {
			simpleFFT = new SimpleFFT<float>(size);
			tmp.resize(0);
		}
		tmp.shrink_to_fit();
	}

	void fft(const Complex* input, Complex* output) {
		if (simpleFFT) return simpleFFT->fft(input, output);
		if (output != input) std::memcpy(output, input, sizeof(Complex)*tmp.size());
		arm_cfft_f32(&instance, reinterpret_cast<float *>(output), 0, 1);
	}
	void fft(const float *inR, const float *inI, float *outR, float *outI) {
		if (simpleFFT) return simpleFFT->fft(inR, inI, outR, outI);
		for (size_t i = 0; i < tmp.size(); ++i) {
			tmp[i] = {inR[i], inI[i]};
		}
		arm_cfft_f32(&instance, reinterpret_cast<float *>(tmp.data()), 0, 1);
		for (size_t i = 0; i < tmp.size(); ++i) {
			auto v = tmp[i];
			outR[i] = v.real();
			outI[i] = v.imag();
		}
	}

	void ifft(const Complex* input, Complex* output) {
		if (simpleFFT) return simpleFFT->ifft(input, output);
		if (output != input) std::memcpy(output, input, sizeof(Complex)*tmp.size());
		auto *outputAsFloat = reinterpret_cast<float *>(output);
		arm_cfft_f32(&instance, outputAsFloat, 1, 1);
		arm_scale_f32(outputAsFloat, float(tmp.size()), outputAsFloat, uint32_t(tmp.size()*2));
	}
	void ifft(const float *inR, const float *inI, float *outR, float *outI) {
		if (simpleFFT) return simpleFFT->ifft(inR, inI, outR, outI);

		for (size_t i = 0; i < tmp.size(); ++i) {
			tmp[i] = {inR[i], inI[i]};
		}
		arm_cfft_f32(&instance, reinterpret_cast<float *>(tmp.data()), 1, 1);
		float scale = tmp.size();
		for (size_t i = 0; i < tmp.size(); ++i) {
			auto v = tmp[i]*scale;
			outR[i] = v.real();
			outI[i] = v.imag();
		}
	}

private:
	static constexpr size_t minSize = 32;
	static constexpr size_t maxSize = 4096;
	arm_cfft_instance_f32 instance;
	SimpleFFT<float> *simpleFFT = nullptr;
	std::vector<Complex> tmp;
};

template<>
struct Pow2RealFFT<float> {
	static constexpr bool prefersSplit = false;

	using Complex = std::complex<float>;

	Pow2RealFFT(size_t size=0) {
		resize(size);
	}
	~Pow2RealFFT() {
		if (simpleFFT) delete simpleFFT;
	}
	Pow2RealFFT(const Pow2RealFFT &other) = delete;
	Pow2RealFFT(Pow2RealFFT &&other) : instance(other.instance), simpleFFT(other.simpleFFT), tmpTime(std::move(other.tmpTime)), tmpFreq(std::move(other.tmpFreq)) {
		other.simpleFFT = nullptr;
	}

	void resize(size_t size) {
		if (simpleFFT) delete simpleFFT;
		simpleFFT = nullptr;

		if (size >= minSize && size <= maxSize) {
			arm_rfft_fast_init_f32(&instance, uint16_t(size));
			tmpTime.resize(size);
			tmpFreq.resize(size/2);
		} else {
			simpleFFT = new SimpleRealFFT<float>(size);
			tmpTime.resize(0);
			tmpFreq.resize(0);
		}
		tmpTime.shrink_to_fit();
		tmpFreq.shrink_to_fit();
	}

	void fft(const float *input, Complex* output) {
		if (simpleFFT) return simpleFFT->fft(input, output);
		std::memcpy(tmpTime.data(), input, sizeof(float)*tmpTime.size());
		arm_rfft_fast_f32(&instance, tmpTime.data(), reinterpret_cast<float *>(output), 0);
	}
	void fft(const float *input, float *outR, float *outI) {
		if (simpleFFT) return simpleFFT->fft(input, outR, outI);
		std::memcpy(tmpTime.data(), input, sizeof(float)*tmpTime.size());
		arm_rfft_fast_f32(&instance, tmpTime.data(), reinterpret_cast<float *>(tmpFreq.data()), 0);
		for (size_t i = 0; i < tmpFreq.size(); ++i) {
			auto v = tmpFreq[i];
			outR[i] = v.real();
			outI[i] = v.imag();
		}
	}

	void ifft(const Complex *freq, float *time) {
		if (simpleFFT) return simpleFFT->ifft(freq, time);
		std::memcpy(tmpFreq.data(), freq, sizeof(Complex)*tmpFreq.size());
		arm_rfft_fast_f32(&instance, reinterpret_cast<float *>(tmpFreq.data()), time, 1);
		arm_scale_f32(time, float(tmpTime.size()), time, uint32_t(tmpTime.size()));
	}
	void ifft(const float *inR, const float *inI, float *outR) {
		if (simpleFFT) return simpleFFT->ifft(inR, inI, outR);

		for (size_t i = 0; i < tmpFreq.size(); ++i) {
			tmpFreq[i] = {inR[i], inI[i]};
		}
		arm_rfft_fast_f32(&instance, reinterpret_cast<float *>(tmpFreq.data()), outR, 1);
		arm_scale_f32(outR, float(tmpTime.size()), outR, uint32_t(tmpTime.size()));
	}

private:
	static constexpr size_t minSize = 32;
	static constexpr size_t maxSize = 4096;
	arm_rfft_fast_instance_f32 instance;
	SimpleRealFFT<float> *simpleFFT = nullptr;
	std::vector<float> tmpTime;
	std::vector<Complex> tmpFreq;
};

}}
