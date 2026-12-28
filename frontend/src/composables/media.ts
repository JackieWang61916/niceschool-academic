import { ref, onBeforeUnmount } from 'vue'

export function useMedia(query:string) {
  const media = window.matchMedia(query)
  const matched = ref(media.matches)
  const sync = () => { matched.value = media.matches }
  media.addEventListener('change',sync)
  onBeforeUnmount(() => media.removeEventListener('change',sync))
  return matched
}
