// Pengubah nada streaming (Signalsmith Stretch). Masukan/keluaran interleaved float.
#pragma once
#include "third_party/signalsmith-stretch.h"
#include <vector>

class PitchCore {
public:
    PitchCore(int channels, int sampleRate, float semitones) : ch(channels) {
        st.presetDefault(channels, (float)sampleRate);
        st.setTransposeSemitones(semitones, 8000.0f / sampleRate);
        latency = st.inputLatency() + st.outputLatency();
        toSkip = latency;
        in.assign(ch, std::vector<float>());
        out.assign(ch, std::vector<float>());
    }
    // Proses n frame interleaved; tambahkan hasil (sudah dikompensasi latensi) ke dst.
    void process(const float *src, int n, std::vector<float> &dst) {
        for (int c = 0; c < ch; ++c) { in[c].resize(n); out[c].resize(n); }
        for (int i = 0; i < n; ++i) for (int c = 0; c < ch; ++c) in[c][i] = src[i * ch + c];
        ptrIn.resize(ch); ptrOut.resize(ch);
        for (int c = 0; c < ch; ++c) { ptrIn[c] = in[c].data(); ptrOut[c] = out[c].data(); }
        st.process(ptrIn.data(), n, ptrOut.data(), n);
        int start = 0;
        if (toSkip > 0) { start = toSkip < n ? toSkip : n; toSkip -= start; }
        for (int i = start; i < n; ++i) for (int c = 0; c < ch; ++c) dst.push_back(out[c][i]);
    }
    // Dorong nol sebanyak latensi agar ekor audio keluar.
    void finish(std::vector<float> &dst) {
        std::vector<float> zeros((size_t)latency * ch, 0.0f);
        process(zeros.data(), latency, dst);
    }
    int ch, latency, toSkip;
private:
    signalsmith::stretch::SignalsmithStretch<float> st;
    std::vector<std::vector<float>> in, out;
    std::vector<float*> ptrIn, ptrOut;
};
