import { onMounted, onBeforeUnmount } from 'vue'

export function useCampusLive(){
  let connection:WebSocket|undefined
  let stopped=false
  let retry=0
  let backoff=1500
  function connect(){
    if(stopped || typeof WebSocket==='undefined' || import.meta.env.MODE==='test')return
    const protocol=location.protocol==='https:'?'wss:':'ws:'
    connection=new WebSocket(protocol+'//'+location.host+'/ws/campus')
    connection.onopen=()=>{backoff=1500}
    connection.onmessage=e=>{
      if(['attendance','notice','jobs'].includes(e.data))window.dispatchEvent(new Event('campus-'+e.data))
    }
    connection.onclose=()=>{
      if(stopped)return
      retry=window.setTimeout(connect,backoff)
      backoff=Math.min(30000,backoff*2)
    }
  }
  onMounted(connect)
  onBeforeUnmount(()=>{stopped=true;window.clearTimeout(retry);connection?.close()})
}
