export const environment = {
  /** The SPA and the API share one origin (dev proxy / nginx), so the API base is relative. */
  apiUrl: '/api',
  /** Default map centre when geolocation is unavailable: Casablanca. The runtime prefers `/api/cities`. */
  defaultCenter: { lat: 33.5731, lng: -7.5898 },
  /** Raster tiles. OSM's public server is fine for development; use your own tile provider in production. */
  mapTilesUrl: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
  /** Production API URL (set via Vercel environment variables, or relative proxy in dev) */
  apiProductionUrl: ''
};
