<script setup lang="ts">
import narrowPhoto from '../assets/campus-800.webp'
import widePhoto from '../assets/campus-1600.webp'

const original = import.meta.env.BASE_URL + 'img/login-background.jpg'
</script>
<template>
  <picture aria-hidden="true">
    <source media="(max-width: 800px)" :srcset="narrowPhoto" type="image/webp" />
    <source :srcset="widePhoto" type="image/webp" />
    <img :src="original" width="2400" height="1600" alt="" fetchpriority="high" decoding="async" />
  </picture>
</template>
<style scoped>
picture, img { display:block; position:absolute; inset:0; width:100%; height:100%; }
img { object-position:50% 48%; object-fit:cover; }
</style>
