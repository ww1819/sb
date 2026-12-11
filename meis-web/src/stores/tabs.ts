import { defineStore } from 'pinia'
import router from '@/router'
import { createHomeTab, getHomePath, isHomePath } from '@/utils/home'
import { clearPersistedTabs } from '@/utils/tabStorage'

export interface TabItem {
  path: string
  title: string
  closable: boolean
}

export interface OpenTabOptions {
  /** 左侧菜单/菜单搜索打开：已有页签时 bump epoch 强制刷新；顶栏切换勿传 */
  fromMenu?: boolean
}

function createInitialState() {
  const home = createHomeTab()
  return {
    tabs: [home] as TabItem[],
    activePath: home.path,
    /** 侧栏再次打开时递增，配合 router-view :key 重建缓存页 */
    menuEpoch: {} as Record<string, number>
  }
}

export const useTabsStore = defineStore('tabs', {
  state: () => createInitialState(),
  getters: {
    viewKey:
      (state) =>
      (path: string, fullPath?: string) =>
        `${fullPath || path}#${state.menuEpoch[path] ?? 0}`
  },
  actions: {
    persist() {
      // 页面刷新后统一回到首页，不再恢复上次标签页
    },
    open(path: string, title: string, opts?: OpenTabOptions) {
      const exists = this.tabs.find((t) => t.path === path)
      if (!exists) {
        this.tabs.push({
          path,
          title,
          closable: !isHomePath(path)
        })
      } else {
        if (title && exists.title !== title) {
          exists.title = title
        }
        // 已打开页签：仅侧栏/菜单搜索再次点开才刷新
        if (opts?.fromMenu) {
          this.menuEpoch[path] = (this.menuEpoch[path] ?? 0) + 1
        }
      }
      this.activePath = path
      this.persist()
      if (router.currentRoute.value.path !== path) {
        router.push(path)
      }
    },
    switchTo(path: string) {
      this.activePath = path
      this.persist()
      if (router.currentRoute.value.path !== path) {
        router.push(path)
      }
    },
    /** 顶栏刷新：重建当前页签内容（与侧栏 fromMenu 同机制） */
    refreshCurrent() {
      const path = this.activePath
      if (!path) return
      this.menuEpoch[path] = (this.menuEpoch[path] ?? 0) + 1
    },
    close(path: string) {
      const tab = this.tabs.find((t) => t.path === path)
      if (!tab?.closable) return
      const idx = this.tabs.findIndex((t) => t.path === path)
      if (idx < 0) return
      this.tabs.splice(idx, 1)
      delete this.menuEpoch[path]
      if (this.activePath === path) {
        const next = this.tabs[idx] ?? this.tabs[idx - 1] ?? this.tabs[0]
        if (next) this.switchTo(next.path)
      } else {
        this.persist()
      }
    },
    closeOthers(keepPath: string) {
      const removed = this.tabs.filter((t) => t.closable && t.path !== keepPath)
      for (const t of removed) delete this.menuEpoch[t.path]
      this.tabs = this.tabs.filter((t) => !t.closable || t.path === keepPath)
      if (!this.tabs.find((t) => t.path === this.activePath)) {
        this.switchTo(keepPath)
      } else {
        this.persist()
      }
    },
    closeAll() {
      const home = this.tabs.find((t) => !t.closable) ?? this.tabs[0]
      const keep = home?.path
      this.menuEpoch = keep ? { [keep]: this.menuEpoch[keep] ?? 0 } : {}
      if (home) {
        this.tabs = [home]
        this.switchTo(home.path)
      }
    },
    reset() {
      clearPersistedTabs()
      const home = createHomeTab()
      this.tabs = [home]
      this.activePath = home.path
      this.menuEpoch = {}
    },
    ensureHomeTab() {
      const homePath = getHomePath()
      const home = this.tabs.find((t) => t.path === homePath)
      if (!home) {
        this.tabs.unshift(createHomeTab())
      } else {
        home.closable = false
        home.title = createHomeTab().title
      }
      const staleHome = this.tabs.find((t) => !t.closable && t.path !== homePath)
      if (staleHome) {
        const idx = this.tabs.indexOf(staleHome)
        this.tabs.splice(idx, 1)
        delete this.menuEpoch[staleHome.path]
      }
      if (!this.tabs.some((t) => t.path === this.activePath)) {
        this.activePath = homePath
      }
      this.persist()
    }
  }
})
