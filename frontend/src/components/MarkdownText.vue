<script setup lang="ts">
import { computed } from 'vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'

const props = defineProps<{ text: string }>()
const safe = computed(() => DOMPurify.sanitize(marked.parse(props.text || '', { async: false }), {
  ALLOWED_TAGS: ['p', 'br', 'strong', 'em', 'del', 'blockquote', 'ul', 'ol', 'li', 'pre', 'code',
    'a', 'img', 'hr', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'table', 'thead', 'tbody', 'tr', 'th', 'td'],
  ALLOWED_ATTR: ['href', 'src', 'alt', 'title'],
  ALLOW_DATA_ATTR: false,
}))
</script>

<template>
  <article class="markdown" v-html="safe" />
</template>

<style scoped>
.markdown { overflow: auto; overflow-wrap: anywhere; line-height: 1.85; color: var(--text); }
.markdown :deep(img) { max-width: 100%; }
.markdown :deep(a) { color: var(--brand); text-decoration: underline; }
.markdown :deep(blockquote), .markdown :deep(pre) { margin: 12px 0; padding: 12px 16px; border-left: 3px solid var(--brand); background: var(--paper); overflow: auto; }
.markdown :deep(td), .markdown :deep(th) { padding: 6px 10px; border: 1px solid var(--line); }
</style>
