export type LinkCategory = 'Work' | 'Social' | 'Personal'

export interface LinkItem {
  id: number
  title: string
  shortUrl: string
  destination: string
  description: string
  category: LinkCategory
  clicks: number
  updatedAt: string
  accent: string
}

export const links: LinkItem[] = [
  { id: 1, title: 'My personal portfolio', shortUrl: 'gogul.link/portfolio', destination: 'gogul.dev', description: 'A collection of my recent work and experiments.', category: 'Work', clicks: 842, updatedAt: 'Updated 2 hours ago', accent: '#e8e2ff' },
  { id: 2, title: 'GitHub profile', shortUrl: 'gogul.link/github', destination: 'github.com/gogul-dev', description: 'Open-source projects, code, and things I am building.', category: 'Social', clicks: 631, updatedAt: 'Updated yesterday', accent: '#e3edf8' },
  { id: 3, title: 'Resume / CV', shortUrl: 'gogul.link/resume', destination: 'drive.google.com/gogul-resume', description: 'The latest version of my professional resume.', category: 'Personal', clicks: 394, updatedAt: 'Updated 3 days ago', accent: '#e1f5ed' },
  { id: 4, title: 'LinkedIn profile', shortUrl: 'gogul.link/linkedin', destination: 'linkedin.com/in/gogul', description: 'Connect with me and follow along with my journey.', category: 'Social', clicks: 278, updatedAt: 'Updated 1 week ago', accent: '#fff0d8' },
]
