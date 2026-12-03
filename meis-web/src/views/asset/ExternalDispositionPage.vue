<template>
  <div class="external-disposition-page">
    <CrudPage
      :config="config"
      delete-url="/asset/external-disposition"
      enable-view
      :default-form-values="defaultForm"
    />
  </div>
</template>

<script setup lang="ts">
import CrudPage from '@/components/CrudPage.vue'
import { getPageConfig } from '@/config/pageRegistry'

const config = getPageConfig('/asset/external-disposition')!
const defaultForm = {
  disposition_type: 'inventory_loss',
  source_system: 'manual',
  sync_status: 'synced'
}
</script>

<style scoped>
.external-disposition-page {
  height: 100%;
  min-height: 0;
}
</style>
