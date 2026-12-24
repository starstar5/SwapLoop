export const demoPhotoCredits = {
  'keyboard.jpg': { author: 'Nilo Velez', slug: '365663b592' },
  'headphones.jpg': { author: 'binitagothe', slug: '93565c0ca1' },
  'racket.jpg': { author: 'binitagothe', slug: '72265be24f' },
  'book.jpg': { author: 'Faisal Ahammad', slug: '667aedd41a' },
  'camera.jpg': { author: 'PRABIN M', slug: '60166f1b12' },
  'bag.jpg': { author: 'Mohammad Shoeb Ansari', slug: '9168ab6669' },
};

const previousSampleNames = {
  'I-4': '《设计心理学》',
  'I-5': '便携胶片相机',
  'I-6': '棉帆布托特包',
};

export function refreshDemoListings(state, sampleItems) {
  for (const sample of sampleItems) {
    const existing = state.items.find((item) => item.id === sample.id);
    if (!existing || existing.photo !== sample.photo) continue;
    if (existing.photoSource === 'Unsplash') existing.photoSource = sample.photoSource;
    if (existing.version !== 1 || existing.name !== previousSampleNames[existing.id]) continue;
    existing.name = sample.name;
    existing.description = sample.description;
  }
  return state;
}
