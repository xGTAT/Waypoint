"""Bounded real-source diagnostic. Never prints credentials or signed request URLs."""
import asyncio, sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from app.core.config import get_settings
from app.core.database import get_service_client
from app.services import usage
from app.services.routing import fetch_routes, RoutingError
s=get_settings();db=get_service_client()
print('TRAFFIC_ENABLED',s.traffic_enabled,'KEY_CONFIGURED',bool(s.tomtom_api_key),'LIMIT',s.tomtom_monthly_limit)
print('MONTHLY_USAGE',db.table('api_usage').select('month,tomtom_calls').eq('month',usage.month_key()).execute().data)
e=db.table('calendar_events').select('id,user_id,lat,lng,travel_mode,place_id,location_source,start_time').eq('id','79e69e49-9e29-4fc6-9cee-c90c8f2ef119').execute().data
if not e: print('TEST_EVENT_NOT_FOUND');sys.exit()
e=e[0];
for r in db.table('trip_outcomes').select('route_key,actual_departed_at,outcome,observation_id').eq('user_id',e['user_id']).eq('event_id',e['id']).execute().data:
 for k,v in r.items():print('FEEDBACK_'+k.upper(),v)
print('TEST_OUTCOME',db.table('trip_outcomes').select('event_id,route_key,travel_mode,actual_departed_at,outcome,planned_leave_at,observation_id').eq('user_id',e['user_id']).eq('event_id',e['id']).execute().data);print('TEST_EVENT_STATE',{k:v for k,v in e.items() if k!='user_id'});print('TEST_PLACES',db.table('places').select('id,name,lat,lng').eq('user_id',e['user_id']).eq('name','WP-TEST-Pune-Station').execute().data);p=db.table('users').select('default_travel_mode,last_lat,last_lng,home_lat,home_lng').eq('id',e['user_id']).execute().data[0]
print('PREFERRED_MODE',p['default_travel_mode'],'TEST_EVENT_HAS_PIN',e['lat'] is not None)
if '--call' in sys.argv and s.traffic_enabled and e['lat'] is not None:
 if not usage.reserve_call(db,min(s.tomtom_monthly_limit,18000)): print('BUDGET_STOP');sys.exit()
 from datetime import datetime,timezone,timedelta
 origin=(p.get('last_lat') or p['home_lat'],p.get('last_lng') or p['home_lng'])
 async def run():
  try:
   r=await fetch_routes(s.tomtom_api_key,origin,(e['lat'],e['lng']),depart_at=datetime.now(timezone.utc)+timedelta(minutes=10),travel_mode=e.get('travel_mode') or p['default_travel_mode'],alternatives=0)
   print('REAL_ROUTES',len(r),'TRAVEL_S',[x.travel_s for x in r])
  except RoutingError as err: print('PROVIDER_RESULT',str(err))
 asyncio.run(run())
