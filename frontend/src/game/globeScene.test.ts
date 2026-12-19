import { describe, expect, test } from 'vitest'
import { areaCenter, COLOR, fillsFor, globeText, hintFillAreas, hintFills, playScene, revealScene, stripeNormal, toGlobe, unwrapAntimeridian, withAlpha, HINT_LABEL_OPACITY } from './globeScene'
import type { MultiPolygon, Polygon } from 'geojson'
import type { PlayedGuess, Result } from './types'

const hit: PlayedGuess = { seq: 1, lat: 48.85, lng: 2.35, result: 'HIT', targetName: 'Paris', rank: 2 }
const miss: PlayedGuess = { seq: 2, lat: 10, lng: 20, result: 'MISS', hint: { level: 'NONE' } }
const regionMiss: PlayedGuess = {
  seq: 3, lat: 12.6, lng: -8.0, result: 'MISS',
  hint: { level: 'REGION', areaName: 'Western Africa', countryCodes: ['384', '466', '686'] },
}
const countryMiss: PlayedGuess = {
  seq: 4, lat: 14.5, lng: -16.0, result: 'MISS',
  hint: { level: 'COUNTRY', areaName: 'Senegal', countryCodes: ['686'] },
}

describe('playScene (spec 004: what the globe draws during play)', () => {
  test('a hit gets a green bullseye ring and its name and rank', () => {
    const scene = playScene([hit], undefined, 50, 5)

    expect(scene.rings).toHaveLength(1)
    expect(scene.rings[0]).toMatchObject({ color: COLOR.hit, width: 3 })
    expect(scene.labels).toEqual([{ lat: 48.85, lng: 2.35, text: 'Paris — place 2 of 5', color: COLOR.hit }])
  })

  test('a miss gets only its bullseye ring — no distance ring (spec 006 AC 15)', () => {
    const scene = playScene([regionMiss], undefined, 50, 5)

    expect(scene.rings.map((r) => [r.color, r.width])).toEqual([[COLOR.hint.REGION, 3]])
  })

  test('a miss is labelled with the area its hint names (spec 006 AC 13)', () => {
    const scene = playScene([regionMiss, countryMiss], undefined, 50, 5)

    expect(scene.labels).toEqual([
      { lat: 12.6, lng: -8.0, text: 'Western Africa', color: withAlpha(COLOR.hint.REGION, HINT_LABEL_OPACITY) },
      { lat: 14.5, lng: -16.0, text: 'Senegal', color: withAlpha(COLOR.hint.COUNTRY, HINT_LABEL_OPACITY) },
    ])
  })

  test('a cold miss shows its tap in the cold colour (spec 006 AC 14)', () => {
    const scene = playScene([miss], undefined, 50, 5)

    expect(scene.rings[0].color).toBe(COLOR.hint.NONE)
    expect(scene.labels).toEqual([{ lat: 10, lng: 20, text: 'Cold', color: withAlpha(COLOR.hint.NONE, HINT_LABEL_OPACITY) }])
  })

  test('the bullseye ring has the bullseye radius', () => {
    const [bullseye] = playScene([miss], undefined, 50, 5).rings
    const north = (ring: { points: { lat: number }[] }) => Math.max(...ring.points.map((p) => p.lat))

    // 1° of latitude is ~111.2 km
    expect(north(bullseye) - 10).toBeCloseTo(50 / 111.2, 1)
  })

  test('a tap in flight gets a pending ring and a placeholder label', () => {
    const scene = playScene([], { lat: 1, lng: 2 }, 50, 5)

    expect(scene.rings).toHaveLength(1)
    expect(scene.rings[0].color).toBe(COLOR.pending)
    expect(scene.labels).toEqual([{ lat: 1, lng: 2, text: '…', color: COLOR.pending }])
  })
})

const result: Result = {
  sessionId: 7,
  questionText: 'Largest French-speaking cities?',
  targets: [
    { name: 'Kinshasa', rank: 1, lat: -4.32, lng: 15.31, found: false, rightCountry: false },
    { name: 'Paris', rank: 2, lat: 48.86, lng: 2.35, found: true, foundByGuess: 1, rightCountry: false },
  ],
  guesses: [hit, miss],
  score: { targetsFound: 1, targetsInRightCountry: 0, unusedGuesses: 0, pointsForTargets: 100, pointsForRightCountry: 0, pointsForUnusedGuesses: 0, total: 100 },
}

describe('revealScene (spec 005: the end reveal)', () => {
  test('every target is labelled with name and rank, green if found, red if not (AC 1, 2)', () => {
    const { labels } = revealScene(result, 50)
    const targets = labels.filter((l) => l.text !== '')

    expect(targets).toEqual([
      { lat: -4.32, lng: 15.31, text: 'Kinshasa — place 1 of 2', color: COLOR.unfound },
      { lat: 48.86, lng: 2.35, text: 'Paris — place 2 of 2', color: COLOR.hit },
    ])
  })

  test('every target gets a bullseye ring at its own position in its colour (AC 2)', () => {
    const { rings } = revealScene(result, 50)
    const centre = (r: { points: { lat: number; lng: number }[] }) =>
      r.points.reduce((sum, p) => sum + p.lat, 0) / r.points.length

    expect(rings.map((r) => r.color)).toEqual([COLOR.unfound, COLOR.hit])
    expect(centre(rings[0])).toBeCloseTo(-4.32, 1)
    expect(centre(rings[1])).toBeCloseTo(48.86, 1)
  })

  test('taps stay as unlabelled markers; no tap rings, no distances (AC 3)', () => {
    const { rings, labels } = revealScene(result, 50)
    const taps = labels.filter((l) => l.text === '')

    expect(taps).toEqual([
      { lat: 48.85, lng: 2.35, text: '', color: COLOR.tap },
      { lat: 10, lng: 20, text: '', color: COLOR.tap },
    ])
    expect(rings).toHaveLength(result.targets.length)
    expect(labels.some((l) => l.text.includes('km'))).toBe(false)
  })

  test('draws nothing that is not in the result (AC 4)', () => {
    const empty: Result = { ...result, targets: [], guesses: [] }

    expect(revealScene(empty, 50)).toEqual({ rings: [], labels: [] })
  })
})

describe('hintFills (spec 006 AC 14: the hinted areas on the globe)', () => {
  test('every country of a hinted area is filled at that level', () => {
    expect(hintFills([regionMiss])).toEqual(new Map([['384', 'REGION'], ['466', 'REGION'], ['686', 'REGION']]))
  })

  test('where hints overlap, each country keeps the hottest one, in any order', () => {
    const expected = new Map([['384', 'REGION'], ['466', 'REGION'], ['686', 'COUNTRY']])

    expect(hintFills([regionMiss, countryMiss])).toEqual(expected)
    expect(hintFills([countryMiss, regionMiss])).toEqual(expected)
  })

  test('cold misses and hits fill nothing', () => {
    expect(hintFills([hit, miss])).toEqual(new Map())
  })

  test('hints stay as they were given, also after a later hit (Q14)', () => {
    const later: PlayedGuess = { seq: 5, lat: 14.7, lng: -17.4, result: 'HIT', targetName: 'Dakar', rank: 1 }

    expect(hintFills([countryMiss, later]).get('686')).toBe('COUNTRY')
  })

  test('the end reveal shows no hint fills (AC 17)', () => {
    expect(fillsFor([regionMiss], result)).toEqual(new Map())
    expect(fillsFor([regionMiss], undefined).size).toBe(3)
  })
})

describe('globeText (spec 006 AC 14a: the globe font has no accented letters)', () => {
  test('accents are dropped, the rest stays', () => {
    expect(globeText("Côte d'Ivoire")).toBe("Cote d'Ivoire")
    expect(globeText('Montréal — place 4 of 5')).toBe('Montreal — place 4 of 5')
    expect(globeText('São Tomé and Príncipe')).toBe('Sao Tome and Principe')
    expect(globeText('Curaçao, Åland, Straße, Øresund')).toBe('Curacao, Aland, Strasse, Oresund')
  })

  test('labels on the globe use it, for hints and for found cities', () => {
    const ci: PlayedGuess = {
      seq: 1, lat: 7.5, lng: -5.5, result: 'MISS',
      hint: { level: 'COUNTRY', areaName: "Côte d'Ivoire", countryCodes: ['384'] },
    }
    const montreal: PlayedGuess = { seq: 2, lat: 45.5, lng: -73.6, result: 'HIT', targetName: 'Montréal', rank: 4 }

    expect(playScene([ci, montreal], undefined, 50, 5).labels.map((l) => l.text))
      .toEqual(["Cote d'Ivoire", 'Montreal — place 4 of 5'])
  })
})

describe('hintFillAreas (spec 006 AC 14: every hinted area gets its own stripes)', () => {
  const africa: PlayedGuess = {
    seq: 1, lat: 0, lng: 37, result: 'MISS',
    hint: { level: 'CONTINENT', areaName: 'Africa', countryCodes: ['384', '404', '686'] },
  }
  const westernAfrica: PlayedGuess = {
    seq: 2, lat: 17, lng: -4, result: 'MISS',
    hint: { level: 'REGION', areaName: 'Western Africa', countryCodes: ['384', '686'] },
  }

  test('each country belongs to the area of its hottest hint', () => {
    expect(hintFillAreas([africa, westernAfrica])).toEqual(new Map([
      ['384', { level: 'REGION', area: 'Western Africa' }],
      ['404', { level: 'CONTINENT', area: 'Africa' }],
      ['686', { level: 'REGION', area: 'Western Africa' }],
    ]))
  })

  test('none in the reveal', () => {
    expect(hintFillAreas([africa], { targets: [], score: {} } as unknown as Result)).toEqual(new Map())
  })
})

describe('stripeNormal (stripes run straight through the middle of their area)', () => {
  const dot = (a: number[], b: number[]) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

  test.each([[0, 0], [9, 17], [50, 10], [-30, 140], [89.9, 0]])('at %s, %s it lies flat on the globe there', (lat, lng) => {
    const center = toGlobe(lat, lng)
    const n = stripeNormal(center)

    expect(Math.hypot(...n)).toBeCloseTo(1, 6)
    // perpendicular to the centre: the stripe system's own "pole" is 90° away from the area
    expect(dot(n, center)).toBeCloseTo(0, 6)
  })

  test('two areas get different stripe directions', () => {
    const europe = stripeNormal(toGlobe(50, 10))
    const africa = stripeNormal(toGlobe(5, 20))

    expect(dot(europe, africa)).toBeLessThan(0.99)
  })

  test('areaCenter is the middle of the points on the sphere', () => {
    const c = areaCenter([[-10, 0], [10, 0]])
    expect(c[0]).toBeCloseTo(toGlobe(0, 0)[0], 6)
    expect(c[1]).toBeCloseTo(toGlobe(0, 0)[1], 6)
    expect(c[2]).toBeCloseTo(toGlobe(0, 0)[2], 6)
  })
})

describe('hint labels are translucent (spec 006 AC 14b)', () => {
  test('the hint name is drawn with reduced alpha, a found city in full', () => {
    const region: PlayedGuess = {
      seq: 1, lat: 17, lng: -4, result: 'MISS',
      hint: { level: 'REGION', areaName: 'Western Africa', countryCodes: ['466'] },
    }
    const hit: PlayedGuess = { seq: 2, lat: 48.9, lng: 2.35, result: 'HIT', targetName: 'Paris', rank: 2 }

    expect(HINT_LABEL_OPACITY).toBeLessThan(1)
    expect(playScene([region, hit], undefined, 50, 5).labels.map((l) => l.color))
      .toEqual([withAlpha(COLOR.hint.REGION, HINT_LABEL_OPACITY), COLOR.hit])
  })

  test('withAlpha turns a hex colour into a translucent one', () => {
    expect(withAlpha('#fb923c', 0.1)).toBe('rgba(251, 146, 60, 0.1)')
    expect(withAlpha('#ffffff', 1)).toBe('rgba(255, 255, 255, 1)')
  })
})

describe('unwrapAntimeridian (a ring across ±180° would freeze the page for seconds)', () => {
  test('a ring that jumps from 179 to -179 continues past 180 instead', () => {
    const chukotka: Polygon = {
      type: 'Polygon',
      coordinates: [[[170, 60], [179, 62], [-179, 64], [-175, 66], [-179, 68], [175, 66], [170, 60]]],
    }

    expect(unwrapAntimeridian(chukotka).coordinates).toEqual(
      [[[170, 60], [179, 62], [181, 64], [185, 66], [181, 68], [175, 66], [170, 60]]],
    )
  })

  test('a hole stays next to its outer ring', () => {
    const fiji: Polygon = {
      type: 'Polygon',
      coordinates: [
        [[178, -18], [-178, -18], [-178, -16], [178, -16], [178, -18]],
        [[-179.5, -17.5], [179.5, -17.5], [179.5, -16.5], [-179.5, -16.5], [-179.5, -17.5]],
      ],
    }

    expect(unwrapAntimeridian(fiji).coordinates[1]).toEqual(
      [[180.5, -17.5], [179.5, -17.5], [179.5, -16.5], [180.5, -16.5], [180.5, -17.5]],
    )
  })

  test('rings that stay on one side are left alone, in multipolygons too', () => {
    const france: MultiPolygon = {
      type: 'MultiPolygon',
      coordinates: [[[[2, 48], [3, 48], [3, 49], [2, 48]]], [[[-53, 4], [-52, 4], [-52, 5], [-53, 4]]]],
    }

    expect(unwrapAntimeridian(france)).toEqual(france)
  })
})
