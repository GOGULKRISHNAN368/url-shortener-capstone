import './LinksToolbar.css'

const filters = ['All links', 'Work', 'Social', 'Personal']

interface LinksToolbarProps { totalLinks: number }

export function LinksToolbar({ totalLinks }: LinksToolbarProps) {
  return (
    <div className="links-toolbar">
      <div className="links-toolbar-heading"><h2 id="links-heading">Your links</h2><span>{totalLinks} total links</span></div>
      <div className="toolbar-controls">
        <label className="search-field"><SearchIcon /><span className="sr-only">Search links</span><input type="search" placeholder="Search links" /></label>
        <div className="filter-group" aria-label="Filter links">{filters.map((filter, index) => <button className={`filter-button${index === 0 ? ' selected' : ''}`} key={filter} type="button">{filter}</button>)}</div>
        <label className="sort-field"><span>Sort by</span><select defaultValue="recent" aria-label="Sort links"><option value="recent">Recently updated</option><option value="clicks">Most clicks</option><option value="name">Name</option></select><ChevronIcon /></label>
      </div>
    </div>
  )
}

function SearchIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8" /><path d="m16 16 5 5" /></svg> }
function ChevronIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m7 10 5 5 5-5" /></svg> }
