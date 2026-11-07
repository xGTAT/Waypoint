"""New bulk spec: no real services, no credentials, no paid API calls."""
from datetime import datetime,timedelta,timezone
from types import SimpleNamespace
from math import ceil
import asyncio
import pytest
from app.services import correction
from app.services.routing import fetch_routes,RoutingError
from app.services.transit import metro_routes,TransitUnavailable
from app.api import dispatch

T=datetime(2026,11,9,8,30,tzinfo=timezone.utc)
def row(kind='late_5_10',depart=-2400,leave=-2400,provider=1800):
    return {'outcome':kind,'actual_departed_at':(T+timedelta(seconds=depart)).isoformat(),
      'planned_leave_at':(T+timedelta(seconds=leave)).isoformat(),'event_start':T.isoformat(),'provider_travel_s':provider}

def test_bucket_is_local_time():
    assert correction.bucket(T)==(1,14)

def test_late_departure_accurate_eta_excluded():
    assert correction.duration_bounds(row(depart=-1200)) is None

def test_early_arrival_only_upper_bound():
    assert correction.duration_bounds(row('on_time')) == (0,2400)

def test_open_ended_bucket_preserved():
    assert correction.duration_bounds(row('late_15_plus')) == (3300,None)

def test_missing_departure_excluded():
    r=row();r['actual_departed_at']=None
    assert correction.duration_bounds(r) is None

def test_conservative_cap_and_no_compounding():
    rows=[row() for _ in range(5)]
    a,n,note=correction.allowance(1800,rows)
    assert a==480 and n==5 and 'often' in note
    assert correction.allowance(1800,rows)[0]==a
    assert correction.allowance(10000,rows)[0] <= 600
    assert correction.allowance(1800,[])[0] >= 0

def test_on_time_not_positive_error():
    a,_,note=correction.allowance(1800,[row('on_time') for _ in range(10)])
    assert a==300 and 'often' not in note

class Resp:
    status_code=200
    def json(self):return {'routes':[]}
class Client:
    def __init__(self):self.params=[]
    async def get(self,url,params):self.params.append(params);return Resp()
def test_one_depart_at_call_and_no_motorcycle():
    c=Client();asyncio.run(fetch_routes('fake',(18,73),(19,74),depart_at=T,travel_mode='car',client=c))
    assert len(c.params)==1 and c.params[0]['departAt']==T.isoformat() and 'arriveAt' not in c.params[0]
    with pytest.raises(RoutingError):asyncio.run(fetch_routes('fake',(18,73),(19,74),travel_mode='motorcycle',client=c))

def test_transit_outside_city_and_closed():
    with pytest.raises(TransitUnavailable,match='No transit data'):metro_routes((28.6,77.2),(28.7,77.3),T)
    with pytest.raises(TransitUnavailable,match='scheduled'):metro_routes((18.50712,73.80525),(18.55762,73.90895),T.replace(hour=19))

def test_pune_metro_scheduled_journey():
    r=metro_routes((18.50712,73.80525),(18.55762,73.90895),T)[0]
    assert 37*60 <= r.travel_s < 70*60 and r.delay_s==0

def test_minute_rounding_always_up():
    from app.services.dispatch import RouteOption
    p=dispatch._summary(RouteOption(0,'x',1000,1933,1801,132,[]),False,False)
    assert p.travel_minutes==33 and p.free_flow_minutes==31 and p.traffic_delay_minutes==3


def test_event_override_empty_payload_resets_to_preferred():
    from app.models.waypoint import EventTravelModeIn
    assert EventTravelModeIn.model_validate({}).model_dump() == {"travel_mode": None}
    assert EventTravelModeIn.model_validate({"travel_mode": None}).model_dump() == {"travel_mode": None}

def test_test_feedback_is_never_learning_evidence():
    r=row();r["route_key"]="test:18.5,73.8>18.6,73.9"
    assert correction.duration_bounds(r) is None
    assert correction.allowance(1800,[r]*10)[1] == 0


def test_today_keeps_all_editable_event_overrides():
    from app.services.calendar_sync import CalendarSyncService
    class Query:
        def select(self, columns):
            assert {"travel_mode", "place_id", "location_source", "buffer_override_minutes"} <= set(columns.replace(" ", "").split(","))
            return self
        def eq(self,*a): return self
        def gte(self,*a): return self
        def lt(self,*a): return self
        def order(self,*a): return self
        def execute(self): return SimpleNamespace(data=[])
    class DB:
        def table(self,name): assert name=="calendar_events"; return Query()
    service=object.__new__(CalendarSyncService);service.db=DB()
    assert asyncio.run(service.get_events_today("test",T)) == []
