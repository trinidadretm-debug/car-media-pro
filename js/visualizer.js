/**
 * CAR MEDIA PRO — AUDIO SPECTRUM VISUALIZER
 * Realtime 60 FPS Canvas Visualizer with Neon Glow & Automotive Styling
 */

class AudioVisualizer {
  constructor(canvasId) {
    this.canvas = document.getElementById(canvasId);
    if (!this.canvas) return;
    this.ctx = this.canvas.getContext('2d');
    this.mode = 'spectrum'; // 'spectrum', 'waveform', 'circular', 'pulse'
    this.animationId = null;
    this.barCount = 36;
    this.idleTick = 0;

    this.resizeCanvas();
    window.addEventListener('resize', () => this.resizeCanvas());
    this.start();
  }

  resizeCanvas() {
    if (!this.canvas) return;
    const rect = this.canvas.getBoundingClientRect();
    this.canvas.width = rect.width * (window.devicePixelRatio || 1);
    this.canvas.height = rect.height * (window.devicePixelRatio || 1);
    this.ctx.scale(window.devicePixelRatio || 1, window.devicePixelRatio || 1);
  }

  setMode(mode) {
    this.mode = mode;
  }

  start() {
    if (this.animationId) cancelAnimationFrame(this.animationId);

    const render = () => {
      this.draw();
      this.animationId = requestAnimationFrame(render);
    };
    this.animationId = requestAnimationFrame(render);
  }

  draw() {
    if (!this.canvas || !this.ctx) return;
    const width = this.canvas.getBoundingClientRect().width;
    const height = this.canvas.getBoundingClientRect().height;

    this.ctx.clearRect(0, 0, width, height);

    const isAudioPlaying = window.audioEngine && window.audioEngine.isPlaying;
    const freqData = window.audioEngine ? window.audioEngine.getFrequencyData() : new Uint8Array(64);

    this.idleTick += 0.05;

    if (this.mode === 'spectrum') {
      this.drawSpectrumBars(width, height, freqData, isAudioPlaying);
    } else if (this.mode === 'waveform') {
      this.drawWaveform(width, height, isAudioPlaying);
    } else if (this.mode === 'pulse') {
      this.drawPulse(width, height, freqData, isAudioPlaying);
    }
  }

  drawSpectrumBars(width, height, freqData, isPlaying) {
    const barWidth = (width / this.barCount) - 3;
    const gradient = this.ctx.createLinearGradient(0, height, 0, 0);
    gradient.addColorStop(0, '#8e24aa');
    gradient.addColorStop(0.6, '#ba68c8');
    gradient.addColorStop(1, '#e040fb');

    this.ctx.fillStyle = gradient;
    this.ctx.shadowBlur = 8;
    this.ctx.shadowColor = 'rgba(224, 64, 251, 0.7)';

    for (let i = 0; i < this.barCount; i++) {
      let magnitude = 0;
      if (isPlaying && freqData && freqData.length > 0) {
        const binIndex = Math.floor((i / this.barCount) * (freqData.length * 0.75));
        magnitude = (freqData[binIndex] || 0) / 255;
      } else {
        // Ambient organic wave animation when idling
        magnitude = 0.15 + 0.12 * Math.sin(this.idleTick + i * 0.35);
      }

      // Curve response for automotive look
      const barHeight = Math.max(4, magnitude * (height - 6));
      const x = i * (barWidth + 3) + 2;
      const y = height - barHeight;

      // Rounded bar
      this.ctx.beginPath();
      const radius = 2;
      this.ctx.moveTo(x + radius, y);
      this.ctx.lineTo(x + barWidth - radius, y);
      this.ctx.quadraticCurveTo(x + barWidth, y, x + barWidth, y + radius);
      this.ctx.lineTo(x + barWidth, height);
      this.ctx.lineTo(x, height);
      this.ctx.lineTo(x, y + radius);
      this.ctx.quadraticCurveTo(x, y, x + radius, y);
      this.ctx.closePath();
      this.ctx.fill();
    }
    this.ctx.shadowBlur = 0;
  }

  drawWaveform(width, height, isPlaying) {
    const timeData = window.audioEngine ? window.audioEngine.getTimeDomainData() : new Uint8Array(64);
    this.ctx.lineWidth = 2.5;
    this.ctx.strokeStyle = '#e040fb';
    this.ctx.shadowBlur = 10;
    this.ctx.shadowColor = 'rgba(224, 64, 251, 0.9)';
    this.ctx.beginPath();

    const sliceWidth = width / (timeData.length || 64);
    let x = 0;

    for (let i = 0; i < timeData.length; i++) {
      let v = 0.5;
      if (isPlaying) {
        v = (timeData[i] / 128.0) * 0.5;
      } else {
        v = 0.5 + 0.08 * Math.sin(this.idleTick * 1.5 + i * 0.1);
      }
      const y = v * height;

      if (i === 0) {
        this.ctx.moveTo(x, y);
      } else {
        this.ctx.lineTo(x, y);
      }
      x += sliceWidth;
    }

    this.ctx.stroke();
    this.ctx.shadowBlur = 0;
  }

  drawPulse(width, height, freqData, isPlaying) {
    const centerX = width / 2;
    const centerY = height / 2;
    let avg = 0;
    if (isPlaying && freqData && freqData.length > 0) {
      let sum = 0;
      for (let i = 0; i < 20; i++) sum += freqData[i];
      avg = sum / 20 / 255;
    } else {
      avg = 0.2 + 0.1 * Math.sin(this.idleTick);
    }

    const radius = 10 + avg * 20;
    this.ctx.beginPath();
    this.ctx.arc(centerX, centerY, radius, 0, Math.PI * 2);
    this.ctx.fillStyle = 'rgba(224, 64, 251, 0.4)';
    this.ctx.shadowBlur = 15;
    this.ctx.shadowColor = '#e040fb';
    this.ctx.fill();
    this.ctx.shadowBlur = 0;
  }
}

window.addEventListener('DOMContentLoaded', () => {
  window.audioVisualizer = new AudioVisualizer('visualizerCanvas');
});
