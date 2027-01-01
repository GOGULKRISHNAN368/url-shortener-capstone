import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { LandingNavbar } from '../components/landing/LandingNavbar'
import { LandingUrlForm } from '../components/landing/LandingUrlForm'
import { analyticsData } from '../data/analyticsPreview'
import { faqs, featureCards, useCases } from '../data/landingContent'
import './LandingPage.css'

export function LandingPage() {
  const inputRef = useRef<HTMLInputElement>(null)

  function focusShortener() {
    document.getElementById('shorten')?.scrollIntoView({ behavior: 'smooth', block: 'center' })
    window.setTimeout(() => inputRef.current?.focus(), 450)
  }

  return (
    <div className="landing-page" id="top">
      <LandingNavbar onGetStarted={focusShortener} />
      <main>
        <section className="hero-section">
          <div className="hero-glow hero-glow-one" /><div className="hero-glow hero-glow-two" /><div className="hero-grid" />
          <div className="hero-content">
            <div className="hero-copy"><span className="hero-pill"><span className="pill-dot" /> A clearer way to share</span><h1>Make every link<br /><em>mean more.</em></h1><p>Shorten long URLs, create memorable links, and discover how your audience engages with every click.</p><div className="hero-proof"><span className="proof-avatars"><i>G</i><i>S</i><i>A</i></span><span>Built for the links you share every day</span></div></div>
            <LandingUrlForm inputRef={inputRef} />
          </div>
          <div className="hero-orbit orbit-one" /><div className="hero-orbit orbit-two" /><div className="hero-link-doodle"><span>https://</span><b>shortly</b><i>/a8xK</i></div>
        </section>
        <LogoStrip />
        <section className="section features-section" id="features"><SectionIntro eyebrow="THE SHORTLY TOOLKIT" title="Everything you need to manage your links." detail="Simple tools for creating, protecting and organizing the links that keep your work moving." /><div className="feature-bento">{featureCards.map((card) => <FeatureCard key={card.title} {...card} />)}</div></section>
        <AnalyticsShowcase />
        <HowItWorks />
        <UseCaseCarousel />
        <SecuritySection />
        <FaqSection />
        <section className="final-cta"><div className="cta-spark cta-spark-one">✦</div><div className="cta-spark cta-spark-two">＋</div><div className="cta-inner"><span className="section-eyebrow light">YOUR NEXT LINK STARTS HERE</span><h2>Ready to make your<br /><em>links work harder?</em></h2><p>Start with one link. Build a clearer sharing habit from there.</p><button className="light-button" type="button" onClick={focusShortener}>Shorten your first link <ArrowIcon /></button></div></section>
      </main>
      <LandingFooter />
    </div>
  )
}

function LogoStrip() { return <div className="logo-strip"><span>For the links behind your</span><div><b>campaigns</b><b>content</b><b>community</b><b>ideas</b></div></div> }

function SectionIntro({ eyebrow, title, detail }: { eyebrow: string; title: string; detail: string }) { return <div className="section-intro"><span className="section-eyebrow">{eyebrow}</span><h2>{title}</h2><p>{detail}</p></div> }

interface FeatureCardProps { eyebrow: string; title: string; description: string; kind: string; size: string; comingSoon?: boolean }
function FeatureCard({ eyebrow, title, description, kind, size, comingSoon }: FeatureCardProps) { return <article className={`feature-card feature-${size} feature-${kind}`}><div className="feature-copy"><span className="feature-eyebrow">{eyebrow}{comingSoon && <small>Coming soon</small>}</span><h3>{title}</h3><p>{description}</p></div><FeatureVisual kind={kind} /></article> }

function FeatureVisual({ kind }: { kind: string }) {
  if (kind === 'shortener') return <div className="visual-shortener"><div className="long-url">https://brand.example.com/collections/launch-summer-2026</div><div className="visual-arrow">↓</div><div className="short-url"><span className="mini-mark"><LinkIcon /></span> shortly.to/launch <span className="mini-copy">⌘</span></div><div className="spark-dot dot-a" /><div className="spark-dot dot-b" /></div>
  if (kind === 'qr') return <div className="visual-phone"><div className="phone-top" /><div className="phone-screen"><QrGraphic /><span>Scan to share</span></div></div>
  if (kind === 'analytics') return <div className="visual-analytics"><div className="mini-chart-heading"><span>Clicks over time</span><b>+24.8%</b></div><ChartGraphic /><div className="mini-stats"><span><b>5,842</b> total clicks</span><span><b>3,916</b> visitors</span></div></div>
  if (kind === 'custom') return <div className="visual-custom"><span>shortly.to/</span><strong>your-brand</strong><span className="availability">✓ Available</span></div>
  if (kind === 'security') return <div className="visual-security"><div className="shield"><ShieldIcon /><span>✓</span></div><div className="security-line"><i /><span>Destination checked</span></div><div className="security-line muted"><i /><span>Safe to share</span></div></div>
  return <div className="visual-management"><div className="management-row heading"><span /><span /><span /></div><div className="management-row"><i /><b>Summer launch</b><em>shortly.to/a8xK</em></div><div className="management-row"><i /><b>Community update</b><em>shortly.to/m2Qp</em></div><div className="management-row"><i /><b>Event registration</b><em>shortly.to/7kLm</em></div></div>
}

function AnalyticsShowcase() {
  const [range, setRange] = useState<keyof typeof analyticsData>('30')
  const data = analyticsData[range]
  return <section className="analytics-section" id="analytics"><div className="analytics-layout"><div className="analytics-copy"><span className="section-eyebrow">SAMPLE ANALYTICS PREVIEW</span><h2>See the story behind every click.</h2><p>When analytics arrive in Shortly, you’ll see more than a number. You’ll see the momentum, channels and audiences that make a link matter.</p><div className="analytics-points"><span><i /> Clicks over time</span><span><i /> Device distribution</span><span><i /> Top-performing links</span></div></div><div className="analytics-window"><div className="window-bar"><span><i /><i /><i /></span><b>Link performance</b><small>Sample preview</small></div><div className="analytics-filters">{(['7', '30', '90'] as const).map((item) => <button key={item} className={range === item ? 'active' : ''} type="button" onClick={() => setRange(item)}>Last {item} days</button>)}</div><div className="analytics-metric-grid"><Metric label="Total clicks" value={data.clicks} change={data.change} /><Metric label="Unique visitors" value={data.visitors} change="+16.1%" /></div><div className="analytics-chart-card"><div className="chart-card-heading"><span>Clicks over time</span><strong>{data.change}</strong></div><ChartGraphic points={data.points} /><div className="chart-labels"><span>Mon</span><span>Tue</span><span>Wed</span><span>Thu</span><span>Fri</span><span>Sat</span><span>Sun</span></div></div><div className="analytics-bottom"><div><span className="mini-label">Top link</span><b>Summer launch</b><small>shortly.to/a8xK</small></div><div><span className="mini-label">Top device</span><b>Mobile <em>68%</em></b><small>Desktop 24% · Other 8%</small></div></div></div></div></section>
}

function Metric({ label, value, change }: { label: string; value: string; change: string }) { return <div className="analytics-metric"><span>{label}</span><strong>{value}</strong><small>{change} <b>vs. previous period</b></small></div> }

function HowItWorks() { const steps = [['01', 'Create', 'Paste your destination and generate a short link.', 'paste'], ['02', 'Share', 'Share your link across social media, email and messaging.', 'share'], ['03', 'Analyze', 'Discover how your audience interacts with your links.', 'analyze']] as const; return <section className="section steps-section" id="how-it-works"><SectionIntro eyebrow="A LITTLE LESS FRICTION" title="From long link to clear insights." detail="Three simple moves between the thing you want to share and the people who matter." /><div className="steps-grid">{steps.map(([number, title, copy, icon]) => <article className="step-card" key={number}><span className="step-number">{number}</span><StepIcon kind={icon} /><h3>{title}</h3><p>{copy}</p>{number !== '03' && <span className="step-connector">→</span>}</article>)}</div></section> }
function StepIcon({ kind }: { kind: string }) { if (kind === 'paste') return <div className="step-icon step-paste"><span>https://</span><b>shortly.to</b></div>; if (kind === 'share') return <div className="step-icon step-share"><ShareIcon /><i /><i /><i /></div>; return <div className="step-icon step-analyze"><ChartIcon /></div> }

function UseCaseCarousel() { const [active, setActive] = useState(0); const touchStartRef = useRef<number | null>(null); const visibleOffset = `translateX(-${active * 310}px)`; function previous() { setActive((current) => Math.max(0, current - 1)) } function next() { setActive((current) => Math.min(useCases.length - 1, current + 1)) } return <section className="section use-case-section" id="use-cases"><div className="carousel-heading"><SectionIntro eyebrow="MADE FOR REAL SHARING" title="Built for the way you share." detail="A flexible link layer for the work, communities and moments that move your audience." /><div className="carousel-controls"><button type="button" aria-label="Previous use case" onClick={previous} disabled={active === 0}>←</button><button type="button" aria-label="Next use case" onClick={next} disabled={active === useCases.length - 1}>→</button></div></div><div className="carousel-viewport" tabIndex={0} onKeyDown={(event) => { if (event.key === 'ArrowLeft') previous(); if (event.key === 'ArrowRight') next() }} onTouchStart={(event) => { touchStartRef.current = event.touches[0]?.clientX ?? null }} onTouchEnd={(event) => { if (touchStartRef.current === null) return; const touchEnd = event.changedTouches[0]?.clientX; if (touchEnd === undefined) return; const distance = touchEnd - touchStartRef.current; if (distance > 40) previous(); if (distance < -40) next(); touchStartRef.current = null }}><div className="carousel-track" style={{ transform: visibleOffset }}>{useCases.map((useCase) => <article className={`use-case-card use-case-${useCase.accent}`} key={useCase.category}><div className="use-case-art"><UseCaseArt icon={useCase.icon} /></div><span className="case-badge">{useCase.category}</span><h3>{useCase.title}</h3><p>{useCase.detail}</p><a href="#shorten">Explore use case <ArrowIcon /></a></article>)}</div></div><div className="carousel-dots">{useCases.map((useCase, index) => <button key={useCase.category} className={index === active ? 'active' : ''} type="button" aria-label={`Show ${useCase.category}`} onClick={() => setActive(index)} />)}</div></section> }

function SecuritySection() { return <section className="security-section" id="security"><div className="security-visual"><div className="security-orbit orbit-a" /><div className="security-orbit orbit-b" /><div className="security-card-main"><div className="big-shield"><ShieldIcon /><span>✓</span></div><b>Destination checked</b><small>shortly.to/a8xK</small><div className="safe-badge">Protected by Shortly safety checks</div></div><div className="security-float security-float-one">HTTPS <span>✓</span></div><div className="security-float security-float-two">Malware scan <span>✓</span></div></div><div className="security-copy"><span className="section-eyebrow">LINK SECURITY</span><h2>Make safer sharing part of every link.</h2><p>Shortly validates every destination and checks for known threats before a link is saved. It’s a thoughtful safety layer for the links you put into the world.</p><div className="security-list"><span><CheckIcon /> HTTP and HTTPS validation</span><span><CheckIcon /> Known phishing detection</span><span><CheckIcon /> Known malware detection</span><span><CheckIcon /> Destination URL validation</span></div><small className="security-note">No safety tool can guarantee protection from every threat. Always use your judgment when sharing online.</small></div></section> }

function FaqSection() { const [open, setOpen] = useState(0); return <section className="section faq-section" id="faq"><SectionIntro eyebrow="QUESTIONS, ANSWERED" title="A clearer link starts with clarity." detail="Everything you need to know about the Shortly workflow today—and where it is headed next." /><div className="faq-list">{faqs.map(([question, answer], index) => <div className={`faq-item${open === index ? ' open' : ''}`} key={question}><button type="button" aria-expanded={open === index} onClick={() => setOpen(open === index ? -1 : index)}><span>{question}</span><i>+</i></button>{open === index && <p>{answer}</p>}</div>)}</div></section> }

function LandingFooter() { return <footer className="landing-footer"><div className="footer-top"><a className="landing-brand footer-brand" href="#top"><span className="brand-symbol"><LinkIcon /></span><span>shortly<span className="brand-dot">.</span></span></a><p>Make every link mean more.<br />A simpler way to share what matters.</p><div className="footer-links"><div><b>Product</b><a href="#features">Features</a><a href="#analytics">Analytics preview</a><a href="#security">Link security</a></div><div><b>Resources</b><a href="#how-it-works">How it works</a><a href="#faq">FAQ</a><Link to="/dashboard">Dashboard</Link></div><div><b>Help</b><a href="mailto:hello@shortly.local">Contact us</a><a href="#top">Back to top ↑</a></div></div></div><div className="footer-bottom"><span>© {new Date().getFullYear()} Shortly. Built for better sharing.</span><span>Privacy · Terms</span></div></footer> }

function ChartGraphic({ points = [34, 45, 39, 58, 49, 72, 64] }: { points?: readonly number[] }) { const path = points.map((point, index) => `${index === 0 ? 'M' : 'L'} ${index * (100 / (points.length - 1))} ${100 - point}`).join(' '); return <svg className="chart-graphic" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true"><defs><linearGradient id="chart-fill" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor="#a991ff" stopOpacity=".32" /><stop offset="1" stopColor="#a991ff" stopOpacity="0" /></linearGradient></defs><path className="chart-area" d={`${path} L 100 100 L 0 100 Z`} /><path className="chart-line" d={path} /></svg> }
function QrGraphic() { return <div className="qr-graphic"><i /><i /><i /><b /><b /><b /></div> }
function UseCaseArt({ icon }: { icon: string }) { return <div className={`case-art-icon case-art-${icon}`}>{icon === 'megaphone' ? <MegaphoneIcon /> : icon === 'bag' ? <BagIcon /> : icon === 'book' ? <BookIcon /> : icon === 'calendar' ? <CalendarIcon /> : icon === 'spark' ? <SparkIcon /> : <StoreIcon />}</div> }
function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ArrowIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6" /></svg> }
function CheckIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m5 12 4 4L19 6" /></svg> }
function ShieldIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3 20 6v5c0 5.2-3.4 8.5-8 10-4.6-1.5-8-4.8-8-10V6l8-3Z" /><path d="m8.5 12 2.2 2.2 4.8-5" /></svg> }
function ShareIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="18" cy="5" r="2.5" /><circle cx="6" cy="12" r="2.5" /><circle cx="18" cy="19" r="2.5" /><path d="m8.2 10.8 7.5-4.4M8.2 13.2l7.5 4.4" /></svg> }
function ChartIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 19V5M4 19h16M8 16v-4M12 16V8M16 16v-7" /></svg> }
function MegaphoneIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m4 13 14 5V6L4 11v2ZM4 13l2 6h3l-1-5M18 9h2a2 2 0 0 1 0 4h-2" /></svg> }
function BagIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 8h14l1 12H4L5 8ZM9 8V6a3 3 0 0 1 6 0v2" /></svg> }
function BookIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 4h10a4 4 0 0 1 4 4v12H9a4 4 0 0 0-4 0V4ZM9 20V8a4 4 0 0 1 4-4" /></svg> }
function CalendarIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="4" y="5" width="16" height="15" rx="2" /><path d="M8 3v4M16 3v4M4 10h16M8 14h.01M12 14h.01M16 14h.01" /></svg> }
function SparkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m12 3 1.7 5.3L19 10l-5.3 1.7L12 17l-1.7-5.3L5 10l5.3-1.7L12 3ZM19 16l.7 2.3L22 19l-2.3.7L19 22l-.7-2.3L16 19l2.3-.7L19 16Z" /></svg> }
function StoreIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 10v10h16V10M3 10l2-6h14l2 6M3 10a3 3 0 0 0 6 0 3 3 0 0 0 6 0 3 3 0 0 0 6 0M9 20v-5h6v5" /></svg> }
