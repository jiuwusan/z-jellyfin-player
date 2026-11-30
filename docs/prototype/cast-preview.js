/* Fictional credits and portraits for design review only. No server requests. */
(() => {
  'use strict';
  const people = [
    {name:'陈砚', role:'饰 黎斯', movieRole:'饰 林远', photo:0},
    {name:'林知夏', role:'饰 沈清禾', movieRole:'饰 许岚', photo:1},
    {name:'周承安', role:'饰 顾先生', movieRole:'饰 老陈', photo:2},
    {name:'许宁', role:'饰 陆夫人', movieRole:'饰 林母', photo:3},
    {name:'沈川', role:'导演', movieRole:'导演', photo:5},
    {name:'江予', role:'编剧', movieRole:'编剧', photo:null}
  ];
  const missing = '<svg viewBox="0 0 48 60" aria-hidden="true"><circle cx="24" cy="21" r="9"/><path d="M8 52v-5a16 16 0 0 1 32 0v5"/></svg>';
  window.CastPreview = {
    render(type, large = false) {
      if(!['movie','series','电影','剧集'].includes(type)) return '';
      const movie = type === 'movie' || type === '电影';
      return `<section class="cast-section${large ? ' cast-large' : ''}" id="cast" aria-labelledby="cast-heading"><h2 id="cast-heading">演职人员</h2><div class="rail cast-rail" role="list" tabindex="0" aria-label="演职人员，可左右滑动">${people.map(person => `<div class="cast-card" role="listitem"><span class="cast-portrait${person.photo === null ? ' cast-missing' : ''}" aria-hidden="true"${person.photo !== null ? ` style="--portrait-x:${person.photo % 3 * 50}%;--portrait-y:${Math.floor(person.photo / 3) * 100}%"` : ''}>${person.photo === null ? missing : ''}</span><span class="cast-name">${person.name}</span><span class="cast-role">${movie ? person.movieRole : person.role}</span></div>`).join('')}</div></section>`;
    }
  };
  // A review-only link can open directly at the new section, without hiding the rest of the page.
  window.addEventListener('load', () => {
    if(new URLSearchParams(location.search).get('section') === 'cast') {
      requestAnimationFrame(() => document.getElementById('cast')?.scrollIntoView({block:'end'}));
    }
  });
})();
