/** Own only this page's animations; CSS leaves content visible without scripting. */
export function installRequirementMotion(root: HTMLElement) {
  // Without matchMedia (tests, old browsers) the page shows without motion.
  const reduced = typeof matchMedia === 'function' ? matchMedia('(prefers-reduced-motion: reduce)') : { matches: true, addEventListener: () => undefined, removeEventListener: () => undefined };
  const seen = new WeakSet<HTMLElement>();
  const played = new Set<string>();
  const animations = new Map<HTMLElement, Animation>();
  const finish = (element: HTMLElement) => {
    element.dataset['revealPlayed'] = 'true';
    if (element.dataset['revealKey']) played.add(element.dataset['revealKey']);
    animations.get(element)?.cancel();
    animations.delete(element);
  };
  const observer = typeof IntersectionObserver === 'function' ? new IntersectionObserver(entries => {
    for (const entry of entries) {
      if (!entry.isIntersecting) continue;
      const element = entry.target as HTMLElement;
      observer?.unobserve(element);
      element.dataset['revealPlayed'] = 'true';
      if (element.dataset['revealKey']) played.add(element.dataset['revealKey']);
      if (reduced.matches || document.visibilityState === 'hidden' || entry.boundingClientRect.bottom <= 0) finish(element);
      else animations.get(element)?.play();
    }
  }, { threshold: 0, rootMargin: '0px 0px 80px 0px' }) : undefined;
  const stop = () => { observer?.disconnect(); [...animations.keys()].forEach(finish); };
  const preference = () => { if (reduced.matches) stop(); };
  reduced.addEventListener('change', preference);
  return {
    refresh() {
      root.querySelectorAll<HTMLElement>('[data-entrance], [data-reveal], .requirement-selected-detail').forEach((element, index) => {
        if (seen.has(element)) return;
        if (element.dataset['revealKey'] && played.has(element.dataset['revealKey'])) { finish(element); return; }
        seen.add(element);
        if (reduced.matches || !element.animate || document.visibilityState === 'hidden') { finish(element); return; }
        const entrance = element.hasAttribute('data-entrance');
        const detail = element.classList.contains('requirement-selected-detail');
        const scroll = !entrance && !detail;
        if (scroll && (!observer || element.getBoundingClientRect().top < innerHeight)) { finish(element); return; }
        const transform = entrance ? 'translateY(8px)' : detail ? 'translateX(6px)' : element.dataset['reveal'] === 'slide' ? 'translateX(-8px)' : 'none';
        const frames = scroll ? [{ opacity: 0, transform }, { opacity: 1, transform: 'none' }] : [{ transform }, { transform: 'none' }];
        const animation = element.animate(frames, { duration: entrance ? 500 : detail ? 180 : element.dataset['reveal'] === 'slide' ? 520 : 480,
          delay: entrance ? Math.min(index * 70, 140) : Math.min(Number(element.dataset['revealDelay']) || 0, 180), easing: 'cubic-bezier(0.22,1,0.36,1)', fill: 'backwards' });
        if (scroll) animation.pause();
        animation.onfinish = () => finish(element);
        animations.set(element, animation);
        if (scroll) observer?.observe(element);
      });
    },
    destroy() { stop(); reduced.removeEventListener('change', preference); },
  };
}
