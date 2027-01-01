import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { LandingNavbar } from '../components/landing/LandingNavbar'
import { LandingUrlForm } from '../components/landing/LandingUrlForm'
import { analyticsData } from '../data/analyticsPreview'
import { faqs, featureCards, useCases } from '../data/landingContent'
import campaignPhoto from '../assets/sunday-run-club.jpg'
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
          <div className="hero-copy">
            <h1>Make every link<br /><em>easy to share.</em></h1>
            <p>Turn long URLs into short links and QR codes. Track clicks and update destinations in one place.</p>
            <LandingUrlForm inputRef={inputRef} />
          </div>
          <figure className="campaign-example">
            <img src={campaignPhoto} alt="Sunday Run Club poster showing a memorable short link and a QR code" fetchPriority="high" />
            <figcaption><LinkIcon /> Example campaign <span>Sunday Run Club</span></figcaption>
          </figure>
        </section>
        <section className="section features-section" id="features" aria-label="Features">
          {featureCards.map(({ kind, title, description }) => (
            <article key={kind}>
              <FeatureIcon kind={kind} />
              <h2>{title}</h2>
              <p>{description}</p>
            </article>
          ))}
        </section>
        <AnalyticsShowcase />
        <HowItWorks />
        <UseCaseCarousel />
        <SecuritySection />
        <FaqSection />
        <section className="final-cta">
          <h2>Have a link to share?</h2>
          <button type="button" onClick={focusShortener}>Shorten your first link <ArrowIcon /></button>
        </section>
      </main>
      <LandingFooter />
    </div>
  )
}

function SectionIntro({ eyebrow, title }: { eyebrow: string; title: string }) {
  return <div className="section-intro"><span className="section-eyebrow">{eyebrow}</span><h2>{title}</h2></div>
}

function FeatureIcon({ kind }: { kind: typeof featureCards[number]['kind'] }) {
  switch (kind) {
    case 'shortener': return <LinkIcon />
    case 'analytics': return <ChartIcon />
    case 'security': return <ShieldIcon />
    case 'qr': return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h3v3h-3zM21 14v7h-4M14 21h.1"/></svg>
    case 'bulk': return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 16v4h16v-4M12 16V3m-5 5 5-5 5 5"/></svg>
    case 'management': return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 20l1-5L17 3l4 4L9 19zM14 6l4 4M14 20h7"/></svg>
  }
}

function AnalyticsShowcase() {
  const [range, setRange] = useState<keyof typeof analyticsData>('30')
  const data = analyticsData[range]
  return (
    <section className="analytics-section" id="analytics">
      <div className="analytics-layout">
        <div>
          <SectionIntro eyebrow="Click analytics" title="Did people open your link?" />
          <p>See when clicks pick up after a newsletter goes out or a poster goes up. Compare your most popular links and check which devices people use.</p>
          <a href="#shorten">Create a short link <ArrowIcon /></a>
        </div>
        <div className="campaign-report">
          <div className="report-heading"><b>Link performance</b><small>Sample data</small></div>
          <div className="report-range">
            {(['7', '30', '90'] as const).map((item) => (
              <button key={item} aria-pressed={range === item} type="button" onClick={() => setRange(item)}>Last {item} days</button>
            ))}
          </div>
          <div className="report-metrics">
            <Metric label="Total clicks" value={data.clicks} change={data.change} />
            <Metric label="Estimated visitors" value={data.visitors} change="+16.1%" />
          </div>
          <div className="report-plot">
            <span>Clicks over time</span>
            <ChartGraphic points={data.points} />
            <div><span>{range} days ago</span><span>Today</span></div>
          </div>
          <div className="report-metrics">
            <div>Top link<b>Sunday Run Club</b><small>short.ly/runclub</small></div>
            <div>Top device<b>Mobile · 68%</b><small>Desktop 24% · Other 8%</small></div>
          </div>
        </div>
      </div>
    </section>
  )
}

function Metric({ label, value, change }: { label: string; value: string; change: string }) {
  return <div>{label}<strong>{value}</strong><small><em>{change}</em> vs. previous period</small></div>
}

function HowItWorks() {
  return (
    <section className="section steps-section" id="how-it-works">
      <SectionIntro eyebrow="How it works" title="From a signup form to a street poster" />
      <ol>
        <li><LinkIcon /><h3>Shorten the signup URL</h3><p>Paste the registration address and sign in to save your new link.</p></li>
        <li><ShareIcon /><h3>Share it in print and online</h3><p>Copy the link into your newsletter and download a QR code for the poster.</p></li>
        <li><ChartIcon /><h3>Check the response</h3><p>Open Analytics to see how many clicks the link received in the days before the event.</p></li>
      </ol>
    </section>
  )
}

function UseCaseCarousel() { const [active, setActive] = useState(0); const touchStartRef = useRef<number | null>(null); const visibleOffset = `translateX(calc(-${active} * (var(--case-width) + 16px)))`; function previous() { setActive((current) => Math.max(0, current - 1)) } function next() { setActive((current) => Math.min(useCases.length - 1, current + 1)) } return <section className="section use-case-section" id="use-cases"><div className="carousel-heading"><SectionIntro eyebrow="Solutions" title="Where short links come in handy" /><div className="carousel-controls"><button type="button" aria-label="Previous use case" onClick={previous} disabled={active === 0}>←</button><button type="button" aria-label="Next use case" onClick={next} disabled={active === useCases.length - 1}>→</button></div></div><div className="carousel-viewport" tabIndex={0} onKeyDown={(event) => { if (event.key === 'ArrowLeft') previous(); if (event.key === 'ArrowRight') next() }} onTouchStart={(event) => { touchStartRef.current = event.touches[0]?.clientX ?? null }} onTouchEnd={(event) => { if (touchStartRef.current === null) return; const touchEnd = event.changedTouches[0]?.clientX; if (touchEnd === undefined) return; const distance = touchEnd - touchStartRef.current; if (distance > 40) previous(); if (distance < -40) next(); touchStartRef.current = null }}><div className="carousel-track" style={{ transform: visibleOffset }}>{useCases.map((useCase) => <article className="use-case-card" key={useCase.category}><div className="use-case-art"><UseCaseArt icon={useCase.icon} /></div><span className="case-badge">{useCase.category}</span><h3>{useCase.title}</h3><p>{useCase.detail}</p><a href="#shorten">Shorten a link <ArrowIcon /></a></article>)}</div></div><div className="carousel-dots">{useCases.map((useCase, index) => <button key={useCase.category} className={index === active ? 'active' : ''} type="button" aria-label={`Show ${useCase.category}`} onClick={() => setActive(index)} />)}</div></section> }


function SecuritySection() {
  return (
    <section className="section security-section" id="security">
      <div>
        <SectionIntro eyebrow="Link security" title="Checks before you share" />
        <p>Shortly validates each destination and checks for known threats before saving a new link.</p>
        <small>No safety check can catch every threat. Only open links you trust.</small>
      </div>
      <ul>
        <li><CheckIcon /> HTTP and HTTPS address validation</li>
        <li><CheckIcon /> Known phishing sites</li>
        <li><CheckIcon /> Known malware sources</li>
      </ul>
    </section>
  )
}

function FaqSection() { const [open, setOpen] = useState(0); return <section className="section faq-section" id="faq"><SectionIntro eyebrow="FAQ" title="Common questions" /><div className="faq-list">{faqs.map(([question, answer], index) => <div className={`faq-item${open === index ? ' open' : ''}`} key={question}><button type="button" aria-expanded={open === index} onClick={() => setOpen(open === index ? -1 : index)}><span>{question}</span><i>+</i></button>{open === index && <p>{answer}</p>}</div>)}</div></section> }

function LandingFooter() { return <footer className="landing-footer"><div className="footer-top"><a className="landing-brand footer-brand" href="#top"><span className="brand-symbol"><LinkIcon /></span><span>shortly<span className="brand-dot">.</span></span></a><p>Short links, QR codes and click analytics.</p><div className="footer-links"><div><b>Product</b><a href="#features">Features</a><a href="#analytics">Analytics preview</a><a href="#security">Link security</a></div><div><b>Resources</b><a href="#how-it-works">How it works</a><a href="#faq">FAQ</a><Link to="/dashboard">Dashboard</Link></div><div><b>Help</b><a href="mailto:hello@shortly.local">Contact us</a><a href="#top">Back to top ↑</a></div></div></div><div className="footer-bottom"><span>© {new Date().getFullYear()} Shortly.</span><span>Privacy · Terms</span></div></footer> }

function ChartGraphic({ points = [34, 45, 39, 58, 49, 72, 64] }: { points?: readonly number[] }) { const path = points.map((point, index) => `${index === 0 ? 'M' : 'L'} ${index * (100 / (points.length - 1))} ${100 - point}`).join(' '); return <svg className="chart-graphic" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true"><defs><linearGradient id="chart-fill" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor="#264ed5" stopOpacity=".32" /><stop offset="1" stopColor="#264ed5" stopOpacity="0" /></linearGradient></defs><path className="chart-area" d={`${path} L 100 100 L 0 100 Z`} /><path className="chart-line" d={path} /></svg> }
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
