export const featureCards = [
  { kind: 'shortener', title: 'Custom short links', description: 'Choose a name people can type from memory, or let Shortly generate a code.' },
  { kind: 'qr', title: 'Printable QR codes', description: 'Pick a colour and download a sharp SVG for a poster, menu or product label.' },
  { kind: 'analytics', title: 'Click analytics', description: 'See which links get clicks, where visitors come from and what devices they use.' },
  { kind: 'bulk', title: 'Bulk shortening', description: 'Upload up to 500 URLs in a CSV. Follow the progress and download the results.' },
  { kind: 'security', title: 'Access controls', description: 'Set a password for a private resource or an expiry date for a limited offer.' },
  { kind: 'management', title: 'Editable destinations', description: 'Change where a link leads without replacing a printed QR code or resending the link.' },
] as const

export const useCases = [
  { category: 'Digital marketing', title: 'Compare channels', detail: 'Create a different link for each newsletter and social post. Group them in a campaign to compare clicks.', icon: 'megaphone' },
  { category: 'E-commerce', title: 'Run a weekend sale', detail: 'Give a promotion a memorable short link and set it to expire when the offer ends.', icon: 'bag' },
  { category: 'Education', title: 'Share a reading list', detail: 'Put a short link on the first slide of a lecture so students can open the reading list on their phones.', icon: 'book' },
  { category: 'Events', title: 'Fill the starting line', detail: 'Print a registration QR code on a flyer. After the run, point the same code to the results.', icon: 'calendar' },
  { category: 'Content creators', title: 'Update a profile link', detail: 'Point your bio link to a new video or article without editing every social profile.', icon: 'spark' },
  { category: 'Small businesses', title: 'Keep menus current', detail: 'Print a QR code once and change its destination whenever you publish a new menu.', icon: 'store' },
] as const

export const faqs = [
  ['What is a URL shortener?', 'A URL shortener gives a long web address a compact alternative. When someone opens the short link, Shortly redirects them to the original destination.'],
  ['How does Shortly work?', 'Paste an HTTP or HTTPS address, then sign in with Google to finish creating your link. You can find it again in My links.'],
  ['Can I customize my short links?', 'Yes. In your dashboard, enter an available alias of 3 to 64 letters or digits when you create a link. Leave the field blank to generate a code.'],
  ['Can I track link clicks?', 'Yes. Filter Analytics by link and date range to see clicks, estimated visitors, referrers, devices and more.'],
  ['How does Shortly check suspicious URLs?', 'Shortly validates the address and checks for known malware and social engineering threats before saving a link. No check catches every threat.'],
  ['Can I generate QR codes?', 'Yes. Open the actions menu for a saved link in My links, choose a colour and download the QR code as an SVG.'],
  ['Do shortened links expire?', 'You can set an expiry date and time when creating a link in your dashboard. Leave it blank for a link without a scheduled expiry.'],
  ['How can I manage my links?', 'Use My links to search, copy, preview, edit or delete a link. Tools & settings lets you organize links into campaigns and import URLs in bulk.'],
] as const
