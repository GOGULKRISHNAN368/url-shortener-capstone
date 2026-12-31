export const featureCards = [
  { eyebrow: 'URL shortener', title: 'Long URLs made beautifully simple.', description: 'Turn a link that gets lost in a text box into something clear, compact and ready to share.', kind: 'shortener', size: 'wide' },
  { eyebrow: 'QR codes', title: 'From screen to scan.', description: 'Bridge print and digital touchpoints with QR codes for campaigns, menus and events.', kind: 'qr', size: 'narrow', comingSoon: true },
  { eyebrow: 'Click analytics', title: 'Understand every click.', description: 'See the patterns behind your links with a simple view of traffic, devices and momentum.', kind: 'analytics', size: 'wide', comingSoon: true },
  { eyebrow: 'Custom links', title: 'Make your links unmistakably yours.', description: 'Build memorable aliases that look intentional wherever you share them.', kind: 'custom', size: 'narrow', comingSoon: true },
  { eyebrow: 'Link security', title: 'Share with greater confidence.', description: 'Every destination is checked for known malware and social-engineering threats before it is shortened.', kind: 'security', size: 'narrow' },
  { eyebrow: 'Link management', title: 'All your links, one organized workspace.', description: 'Keep the links you use most close at hand in the Shortly dashboard.', kind: 'management', size: 'wide' },
] as const

export const useCases = [
  { category: 'Digital marketing', title: 'Give every campaign a clear next step.', detail: 'Make campaign links easy to remember, share and compare.', accent: 'violet', icon: 'megaphone' },
  { category: 'E-commerce', title: 'Turn product interest into a simple tap.', detail: 'Keep product and promotion links tidy across every channel.', accent: 'peach', icon: 'bag' },
  { category: 'Education', title: 'Make resources easier to reach.', detail: 'Share reading lists, lessons and resources without the clutter.', accent: 'mint', icon: 'book' },
  { category: 'Events', title: 'Keep the room moving.', detail: 'Put schedules, registration and follow-ups one scan away.', accent: 'sky', icon: 'calendar' },
  { category: 'Content creators', title: 'One link for your next big idea.', detail: 'Send your audience to the right story, video or collection.', accent: 'rose', icon: 'spark' },
  { category: 'Small businesses', title: 'Look polished at every touchpoint.', detail: 'Create a consistent link experience without a complicated setup.', accent: 'gold', icon: 'store' },
] as const

export const faqs = [
  ['What is a URL shortener?', 'A URL shortener turns a long web address into a compact link that is easier to share, remember and manage.'],
  ['How does Shortly work?', 'Paste a valid HTTP or HTTPS destination into Shortly. We check it with our safety provider, create a short code, and save it in your workspace.'],
  ['Can I customize my short links?', 'Custom aliases are planned for a future Shortly release. The current product creates reliable short links automatically.'],
  ['Can I track link clicks?', 'Click analytics are on the product roadmap. The dashboard is structured to make link performance easy to add as the feature matures.'],
  ['How does Shortly check suspicious URLs?', 'Shortly validates the destination format and checks known malware and social-engineering threats before saving a new link. No safety tool can guarantee protection from every threat.'],
  ['Can I generate QR codes?', 'QR code generation is coming soon. The landing page shows the planned workflow without pretending it is available today.'],
  ['Do shortened links expire?', 'Links created in the current app do not have an automatic expiration date.'],
  ['How can I manage my links?', 'Open the dashboard to see your saved links, search the workspace and keep your sharing library organized.'],
] as const
