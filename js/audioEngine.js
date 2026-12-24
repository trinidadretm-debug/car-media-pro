/**
 * CAR MEDIA PRO — AUDIO ENGINE
 * Web Audio API Engine with 10-Band Graphic Equalizer, Analyser & Stream Controller
 */

class AudioEngine {
  constructor() {
    this.audioContext = null;
    this.audioElement = new Audio();
    this.audioElement.crossOrigin = "anonymous";
    this.audioElement.preload = "auto";
    
    this.sourceNode = null;
    this.analyser = null;
    this.masterGain = null;
    this.bassBoostFilter = null;
    this.loudnessFilter = null;
    this.eqFilters = [];
    
    this.frequencies = [60, 120, 250, 500, 1000, 2000, 4000, 8000, 16000];
    this.currentGains = new Array(this.frequencies.length).fill(0);
    
    this.isInitialized = false;
    this.isPlaying = false;
    this.isMuted = false;
    this.currentVolume = 0.8;

    this.presets = {
      'Flat': [0, 0, 0, 0, 0, 0, 0, 0, 0],
      'Rock': [4.5, 3, -1, -2, 1, 3, 5, 6, 6.5],
      'Pop': [-1.5, -0.5, 2, 4, 4.5, 3, 0, 1, 2],
      'Jazz': [3, 2, 0, 2, -1.5, -1.5, 0, 2, 3.5],
      'Classical': [4, 3, 2, 1, -1, -1, 0, 2.5, 4],
      'Dance': [6, 5, 2, 0, 1, 3, 4.5, 4, 3],
      'Bass Boost': [8, 6.5, 4, 1.5, 0, -1, -1, 0, 1],
      'Vocal': [-2, -1, 1, 4, 5, 4, 2, 0, -1],
      'Electronic': [5.5, 4.5, 1, -1, -2, 2, 4, 5, 5.5],
      'Car': [5, 4, 1, 2, 3, 2, 3, 4, 4.5],
      'Custom': [0, 0, 0, 0, 0, 0, 0, 0, 0]
    };

    this.currentPreset = 'Car';
    this.setupListeners();
  }

  initContext() {
    if (this.isInitialized) return;

    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      this.audioContext = new AudioCtx();

      // Master Gain Node
      this.masterGain = this.audioContext.createGain();
      this.masterGain.gain.setValueAtTime(this.currentVolume, this.audioContext.currentTime);

      // Analyser Node for Realtime Visualizer
      this.analyser = this.audioContext.createAnalyser();
      this.analyser.fftSize = 256;
      this.analyser.smoothingTimeConstant = 0.82;

      // Bass Boost (LowShelf at 80Hz)
      this.bassBoostFilter = this.audioContext.createBiquadFilter();
      this.bassBoostFilter.type = 'lowshelf';
      this.bassBoostFilter.frequency.setValueAtTime(80, this.audioContext.currentTime);
      this.bassBoostFilter.gain.setValueAtTime(4.0, this.audioContext.currentTime);

      // Loudness Filter (HighShelf at 10kHz)
      this.loudnessFilter = this.audioContext.createBiquadFilter();
      this.loudnessFilter.type = 'highshelf';
      this.loudnessFilter.frequency.setValueAtTime(10000, this.audioContext.currentTime);
      this.loudnessFilter.gain.setValueAtTime(2.5, this.audioContext.currentTime);

      // Media Element Source
      this.sourceNode = this.audioContext.createMediaElementSource(this.audioElement);

      // Build 10-Band Peaking Filters
      let previousNode = this.sourceNode;
      this.eqFilters = this.frequencies.map((freq, index) => {
        const filter = this.audioContext.createBiquadFilter();
        if (index === 0) {
          filter.type = 'lowshelf';
        } else if (index === this.frequencies.length - 1) {
          filter.type = 'highshelf';
        } else {
          filter.type = 'peaking';
          filter.Q.setValueAtTime(1.4, this.audioContext.currentTime);
        }
        filter.frequency.setValueAtTime(freq, this.audioContext.currentTime);
        filter.gain.setValueAtTime(this.presets[this.currentPreset][index] || 0, this.audioContext.currentTime);

        previousNode.connect(filter);
        previousNode = filter;
        return filter;
      });

      // Chain: Filters -> BassBoost -> Loudness -> Analyser -> MasterGain -> Destination
      previousNode.connect(this.bassBoostFilter);
      this.bassBoostFilter.connect(this.loudnessFilter);
      this.loudnessFilter.connect(this.analyser);
      this.analyser.connect(this.masterGain);
      this.masterGain.connect(this.audioContext.destination);

      this.isInitialized = true;
      console.log("AudioEngine initialized successfully with 10-Band Equalizer & Analyser.");
    } catch (err) {
      console.warn("Web Audio API AudioContext pending user gesture or restricted:", err);
    }
  }

  setupListeners() {
    this.audioElement.addEventListener('playing', () => {
      this.isPlaying = true;
      document.dispatchEvent(new CustomEvent('carAudioStateChange', { detail: { state: 'playing' } }));
    });

    this.audioElement.addEventListener('pause', () => {
      this.isPlaying = false;
      document.dispatchEvent(new CustomEvent('carAudioStateChange', { detail: { state: 'paused' } }));
    });

    this.audioElement.addEventListener('timeupdate', () => {
      document.dispatchEvent(new CustomEvent('carAudioTimeUpdate', { 
        detail: { 
          currentTime: this.audioElement.currentTime,
          duration: this.audioElement.duration || 0
        } 
      }));
    });

    this.audioElement.addEventListener('error', (e) => {
      console.warn("Audio Element error:", e);
      document.dispatchEvent(new CustomEvent('carAudioError', { detail: { error: e } }));
    });

    this.audioElement.addEventListener('ended', () => {
      document.dispatchEvent(new CustomEvent('carAudioEnded'));
    });
  }

  async resumeContext() {
    if (!this.isInitialized) {
      this.initContext();
    }
    if (this.audioContext && this.audioContext.state === 'suspended') {
      await this.audioContext.resume();
    }
  }

  async loadAndPlay(url) {
    await this.resumeContext();
    if (!url) return;

    try {
      this.audioElement.src = url;
      await this.audioElement.play();
      this.isPlaying = true;
    } catch (err) {
      console.warn("Autoplay block or stream load error:", err);
      // Still mark as attempting
    }
  }

  togglePlayPause() {
    this.resumeContext();
    if (this.audioElement.paused) {
      this.audioElement.play().catch(e => console.warn(e));
    } else {
      this.audioElement.pause();
    }
  }

  pause() {
    this.audioElement.pause();
  }

  seek(timeSeconds) {
    if (Number.isFinite(timeSeconds) && this.audioElement.duration) {
      this.audioElement.currentTime = Math.max(0, Math.min(timeSeconds, this.audioElement.duration));
    }
  }

  setVolume(normalizedVal) {
    this.currentVolume = Math.max(0, Math.min(1, normalizedVal));
    if (this.masterGain && this.audioContext) {
      this.masterGain.gain.setValueAtTime(this.isMuted ? 0 : this.currentVolume, this.audioContext.currentTime);
    }
    this.audioElement.volume = this.isMuted ? 0 : this.currentVolume;
  }

  toggleMute() {
    this.isMuted = !this.isMuted;
    this.setVolume(this.currentVolume);
    return this.isMuted;
  }

  setBandGain(bandIndex, gainDb) {
    if (bandIndex < 0 || bandIndex >= this.eqFilters.length) return;
    this.currentGains[bandIndex] = gainDb;
    if (this.eqFilters[bandIndex] && this.audioContext) {
      this.eqFilters[bandIndex].gain.setValueAtTime(gainDb, this.audioContext.currentTime);
    }
    this.currentPreset = 'Custom';
  }

  setPreset(presetName) {
    if (!this.presets[presetName]) return;
    this.currentPreset = presetName;
    const gains = this.presets[presetName];
    gains.forEach((gain, index) => {
      this.currentGains[index] = gain;
      if (this.eqFilters[index] && this.audioContext) {
        this.eqFilters[index].gain.setValueAtTime(gain, this.audioContext.currentTime);
      }
    });
    return gains;
  }

  setBassBoost(enabled) {
    if (!this.bassBoostFilter || !this.audioContext) return;
    const gain = enabled ? 5.0 : 0;
    this.bassBoostFilter.gain.setValueAtTime(gain, this.audioContext.currentTime);
  }

  setLoudness(enabled) {
    if (!this.loudnessFilter || !this.audioContext) return;
    const gain = enabled ? 3.0 : 0;
    this.loudnessFilter.gain.setValueAtTime(gain, this.audioContext.currentTime);
  }

  getFrequencyData() {
    if (!this.analyser) return new Uint8Array(32);
    const data = new Uint8Array(this.analyser.frequencyBinCount);
    this.analyser.getByteFrequencyData(data);
    return data;
  }

  getTimeDomainData() {
    if (!this.analyser) return new Uint8Array(32);
    const data = new Uint8Array(this.analyser.fftSize);
    this.analyser.getByteTimeDomainData(data);
    return data;
  }
}

window.audioEngine = new AudioEngine();
