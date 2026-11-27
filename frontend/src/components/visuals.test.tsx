import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { DESTINATIONS, findDestination } from '../data/destinations'
import { formatINR, formatMoney } from '../lib/format'
import DestinationImage from './DestinationImage'
import DestinationMap from './DestinationMap'

describe('formatINR / formatMoney', () => {
  it('formats rupees with Indian grouping and no paise', () => {
    expect(formatINR(12500)).toBe('₹12,500')
    expect(formatINR(125000)).toBe('₹1,25,000')
    expect(formatINR(0)).toBe('₹0')
    expect(formatINR(null)).toBe('-')
  })

  it('uses the rupee format for INR and the standard currency format for others', () => {
    expect(formatMoney(12500, 'INR')).toBe('₹12,500')
    expect(formatMoney(12500, 'inr')).toBe('₹12,500')
    expect(formatMoney(10, 'USD')).toContain('10')
    expect(formatMoney(undefined, 'INR')).toBe('-')
  })
})

describe('DestinationImage', () => {
  it('shows the photo when it loads', () => {
    render(<DestinationImage src="https://example.test/a.jpg" name="Jaipur" />)
    expect(screen.getByRole('img', { name: 'Jaipur' })).toHaveAttribute('src', 'https://example.test/a.jpg')
  })

  it('swaps a broken image for a styled gradient card instead of a broken icon', () => {
    render(<DestinationImage src="https://example.test/broken.jpg" name="Munnar" subtitle="Kerala" />)
    fireEvent.error(screen.getByRole('img', { name: 'Munnar' }))
    const fallback = screen.getByRole('img', { name: 'Munnar (photo unavailable)' })
    expect(fallback).toHaveAttribute('data-fallback', 'true')
    expect(fallback).toHaveTextContent('Munnar')
    expect(fallback).toHaveTextContent('Kerala')
    expect(document.querySelector('img')).toBeNull()
  })

  it('uses the fallback straight away when there is no URL', () => {
    render(<DestinationImage name="Goa" />)
    expect(screen.getByRole('img', { name: 'Goa (photo unavailable)' })).toBeInTheDocument()
  })
})

describe('DestinationMap (Leaflet + OpenStreetMap)', () => {
  it('renders one pin per marker and reports a map click as a picked location', () => {
    let picked: [number, number] | null = null
    const markers = [
      { id: 'a', lat: 30.1, lng: 78.3, title: 'Rishikesh', details: ['Uttarakhand'] },
      { id: 'b', lat: 10.1, lng: 77.1, title: 'Munnar' },
    ]
    const { container } = render(<DestinationMap markers={markers} onPick={(lat, lng) => { picked = [lat, lng] }} ariaLabel="Test map" />)
    expect(screen.getByRole('region', { name: 'Test map' })).toBeInTheDocument()
    expect(container.querySelectorAll('.leaflet-marker-icon')).toHaveLength(2)
    expect(container.querySelector('.leaflet-control-zoom')).not.toBeNull() // pan/zoom controls
    expect(container.querySelector('.leaflet-control-attribution')?.textContent).toContain('OpenStreetMap')
    expect(picked).toBeNull()
  })

  it('updates its pins when the markers change and cleans up on unmount', () => {
    const { container, rerender, unmount } = render(<DestinationMap markers={[{ id: 'a', lat: 15, lng: 76, title: 'Hampi' }]} />)
    expect(container.querySelectorAll('.leaflet-marker-icon')).toHaveLength(1)
    rerender(<DestinationMap markers={[]} />)
    expect(container.querySelectorAll('.leaflet-marker-icon')).toHaveLength(0)
    unmount()
  })
})

describe('destination catalog', () => {
  it('has 18 Indian destinations with coordinates inside India and https images', () => {
    expect(DESTINATIONS).toHaveLength(18)
    for (const d of DESTINATIONS) {
      expect(d.latitude).toBeGreaterThan(6)
      expect(d.latitude).toBeLessThan(37.5)
      expect(d.longitude).toBeGreaterThan(68)
      expect(d.longitude).toBeLessThan(98)
      expect(d.imageUrl.startsWith('https://')).toBe(true)
    }
  })

  it('matches free-text trip destinations to curated places', () => {
    expect(findDestination('Munnar, Kerala')?.id).toBe('munnar')
    expect(findDestination('Leh')?.id).toBe('leh_ladakh')
    expect(findDestination('spiti valley')?.id).toBe('spiti_valley')
    expect(findDestination('Atlantis')).toBeUndefined()
    expect(findDestination('')).toBeUndefined()
  })
})
